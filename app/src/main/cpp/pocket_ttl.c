#include <arpa/inet.h>
#include <errno.h>
#include <linux/netfilter.h>
#include <linux/netfilter/nfnetlink.h>
#include <linux/netfilter/nfnetlink_queue.h>
#include <linux/netlink.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

/* The queue number encodes the target value. IPv4 and IPv6 use separate ranges
 * so the same TTL/Hop-Limit value never collides across families and the family
 * can be derived from the queue number:
 *   60001..60255 -> IPv4 TTL, target = num - QUEUE_V4_BASE
 *   60257..60511 -> IPv6 Hop-Limit, target = num - QUEUE_V6_BASE            */
#define QUEUE_V4_BASE 60000
#define QUEUE_V6_BASE 60256
#define MAX_QUEUES 64
#define PKT_BUF_SIZE 70000

/* The daemon verifies this version from `--version` output. Older binaries do
 * not recognize IPv6 queues and bind only AF_INET, so the daemon refuses to
 * start an incompatible helper. */
#define POCKET_TTL_VERSION 2

static int queue_is_ipv6(uint16_t queue_num) { return queue_num > QUEUE_V6_BASE && queue_num <= QUEUE_V6_BASE + 255; }

static int queue_target_value(uint16_t queue_num) {
    return queue_is_ipv6(queue_num) ? (int)queue_num - QUEUE_V6_BASE : (int)queue_num - QUEUE_V4_BASE;
}

static uint16_t queue_family(uint16_t queue_num) { return queue_is_ipv6(queue_num) ? AF_INET6 : AF_INET; }

static volatile sig_atomic_t running = 1;

static void handle_signal(int sig) {
    (void)sig;
    running = 0;
}

static uint16_t ipv4_checksum(const uint8_t *hdr, size_t len) {
    uint32_t sum = 0;
    for (size_t i = 0; i + 1 < len; i += 2) {
        sum += ((uint32_t)hdr[i] << 8) | hdr[i + 1];
    }
    if (len & 1) {
        sum += (uint32_t)hdr[len - 1] << 8;
    }
    while (sum >> 16) {
        sum = (sum & 0xFFFFu) + (sum >> 16);
    }
    return (uint16_t)(~sum & 0xFFFFu);
}

static struct nlattr *add_attr(struct nlmsghdr *nlh, size_t max_len, uint16_t type,
                               const void *data, uint16_t len) {
    size_t attr_len = NLA_HDRLEN + len;
    if ((size_t)nlh->nlmsg_len + NLA_ALIGN(attr_len) > max_len) {
        return NULL;
    }
    struct nlattr *attr = (struct nlattr *)((uint8_t *)nlh + nlh->nlmsg_len);
    attr->nla_type = type;
    attr->nla_len = (uint16_t)attr_len;
    if (len > 0 && data != NULL) {
        memcpy((uint8_t *)attr + NLA_HDRLEN, data, len);
    }
    nlh->nlmsg_len += (uint32_t)NLA_ALIGN(attr_len);
    return attr;
}

static int send_nl(int fd, struct nlmsghdr *nlh) {
    struct sockaddr_nl dst;
    memset(&dst, 0, sizeof(dst));
    dst.nl_family = AF_NETLINK;
    return sendto(fd, nlh, nlh->nlmsg_len, 0, (struct sockaddr *)&dst, sizeof(dst)) >= 0 ? 0 : -1;
}

static int send_cfg_cmd(int fd, uint16_t queue_num, uint8_t cmd_code, uint16_t pf) {
    uint8_t buf[256];
    memset(buf, 0, sizeof(buf));
    struct nlmsghdr *nlh = (struct nlmsghdr *)buf;
    nlh->nlmsg_len = NLMSG_LENGTH(sizeof(struct nfgenmsg));
    nlh->nlmsg_type = (NFNL_SUBSYS_QUEUE << 8) | NFQNL_MSG_CONFIG;
    nlh->nlmsg_flags = NLM_F_REQUEST | NLM_F_ACK;

    struct nfgenmsg *nfg = (struct nfgenmsg *)NLMSG_DATA(nlh);
    nfg->nfgen_family = AF_UNSPEC;
    nfg->version = NFNETLINK_V0;
    nfg->res_id = htons(queue_num);

    struct nfqnl_msg_config_cmd cmd;
    cmd.command = cmd_code;
    cmd._pad = 0;
    cmd.pf = htons(pf);
    add_attr(nlh, sizeof(buf), NFQA_CFG_CMD, &cmd, sizeof(cmd));

    if (send_nl(fd, nlh) < 0) return -1;
    uint8_t ack[256];
    ssize_t r = recv(fd, ack, sizeof(ack), 0);
    if (r < (ssize_t)sizeof(struct nlmsghdr)) return -1;
    struct nlmsghdr *ack_hdr = (struct nlmsghdr *)ack;
    if (ack_hdr->nlmsg_type == NLMSG_ERROR) {
        struct nlmsgerr *err = (struct nlmsgerr *)NLMSG_DATA(ack_hdr);
        return err->error == 0 ? 0 : -1;
    }
    return 0;
}

static int send_cfg_params(int fd, uint16_t queue_num) {
    uint8_t buf[256];
    memset(buf, 0, sizeof(buf));
    struct nlmsghdr *nlh = (struct nlmsghdr *)buf;
    nlh->nlmsg_len = NLMSG_LENGTH(sizeof(struct nfgenmsg));
    nlh->nlmsg_type = (NFNL_SUBSYS_QUEUE << 8) | NFQNL_MSG_CONFIG;
    nlh->nlmsg_flags = NLM_F_REQUEST | NLM_F_ACK;

    struct nfgenmsg *nfg = (struct nfgenmsg *)NLMSG_DATA(nlh);
    nfg->nfgen_family = AF_UNSPEC;
    nfg->version = NFNETLINK_V0;
    nfg->res_id = htons(queue_num);

    struct nfqnl_msg_config_params params;
    params.copy_range = htonl(0xffff);
    params.copy_mode = NFQNL_COPY_PACKET;
    add_attr(nlh, sizeof(buf), NFQA_CFG_PARAMS, &params, sizeof(params));

    uint32_t qmaxlen = htonl(4096);
    add_attr(nlh, sizeof(buf), NFQA_CFG_QUEUE_MAXLEN, &qmaxlen, sizeof(qmaxlen));

    if (send_nl(fd, nlh) < 0) return -1;
    uint8_t ack[256];
    ssize_t r = recv(fd, ack, sizeof(ack), 0);
    if (r < (ssize_t)sizeof(struct nlmsghdr)) return -1;
    struct nlmsghdr *ack_hdr = (struct nlmsghdr *)ack;
    if (ack_hdr->nlmsg_type == NLMSG_ERROR) {
        struct nlmsgerr *err = (struct nlmsgerr *)NLMSG_DATA(ack_hdr);
        return err->error == 0 ? 0 : -1;
    }
    return 0;
}

static void send_verdict(int fd, uint16_t queue_num, uint32_t packet_id_be,
                         const uint8_t *payload, uint16_t payload_len) {
    static uint8_t tx_buf[PKT_BUF_SIZE];
    struct nlmsghdr *nlh = (struct nlmsghdr *)tx_buf;
    memset(nlh, 0, NLMSG_HDRLEN + sizeof(struct nfgenmsg));
    nlh->nlmsg_len = NLMSG_LENGTH(sizeof(struct nfgenmsg));
    nlh->nlmsg_type = (NFNL_SUBSYS_QUEUE << 8) | NFQNL_MSG_VERDICT;
    nlh->nlmsg_flags = NLM_F_REQUEST;

    struct nfgenmsg *nfg = (struct nfgenmsg *)NLMSG_DATA(nlh);
    nfg->nfgen_family = AF_UNSPEC;
    nfg->version = NFNETLINK_V0;
    nfg->res_id = htons(queue_num);

    struct nfqnl_msg_verdict_hdr verdict;
    verdict.verdict = htonl(NF_ACCEPT);
    verdict.id = packet_id_be;
    add_attr(nlh, sizeof(tx_buf), NFQA_VERDICT_HDR, &verdict, sizeof(verdict));

    if (payload != NULL && payload_len > 0) {
        add_attr(nlh, sizeof(tx_buf), NFQA_PAYLOAD, payload, payload_len);
    }
    send_nl(fd, nlh);
}

static void process_message(int fd, struct nlmsghdr *nlh) {
    if (nlh->nlmsg_type != ((NFNL_SUBSYS_QUEUE << 8) | NFQNL_MSG_PACKET)) {
        return;
    }
    if (nlh->nlmsg_len < NLMSG_LENGTH(sizeof(struct nfgenmsg))) {
        return;
    }
    struct nfgenmsg *nfg = (struct nfgenmsg *)NLMSG_DATA(nlh);
    uint16_t queue_num = ntohs(nfg->res_id);
    int target_ttl = queue_target_value(queue_num);

    struct nfqnl_msg_packet_hdr *ph = NULL;
    uint8_t *payload = NULL;
    uint16_t payload_len = 0;

    int attr_space = (int)nlh->nlmsg_len - (int)NLMSG_LENGTH(sizeof(struct nfgenmsg));
    struct nlattr *attr = (struct nlattr *)((uint8_t *)nfg + NLMSG_ALIGN(sizeof(struct nfgenmsg)));
    while (attr_space >= NLA_HDRLEN && attr->nla_len >= NLA_HDRLEN &&
           (int)attr->nla_len <= attr_space) {
        uint16_t type = attr->nla_type & NLA_TYPE_MASK;
        uint16_t dlen = attr->nla_len - NLA_HDRLEN;
        uint8_t *dptr = (uint8_t *)attr + NLA_HDRLEN;
        if (type == NFQA_PACKET_HDR && dlen >= sizeof(struct nfqnl_msg_packet_hdr)) {
            ph = (struct nfqnl_msg_packet_hdr *)dptr;
        } else if (type == NFQA_PAYLOAD) {
            payload = dptr;
            payload_len = dlen;
        }
        int step = (int)NLA_ALIGN(attr->nla_len);
        if (step > attr_space) {
            break;
        }
        attr_space -= step;
        attr = (struct nlattr *)((uint8_t *)attr + step);
    }

    if (ph == NULL) {
        return;
    }

    int modified = 0;
    if (payload != NULL && target_ttl >= 1 && target_ttl <= 255) {
        uint8_t version = payload_len > 0 ? (payload[0] >> 4) : 0;
        if (version == 4 && payload_len >= 20) {
            size_t ihl = (size_t)(payload[0] & 0x0F) * 4u;
            if (ihl >= 20 && ihl <= payload_len && payload[8] != (uint8_t)target_ttl) {
                payload[8] = (uint8_t)target_ttl;
                payload[10] = 0;
                payload[11] = 0;
                uint16_t csum = ipv4_checksum(payload, ihl);
                payload[10] = (uint8_t)(csum >> 8);
                payload[11] = (uint8_t)(csum & 0xFF);
                modified = 1;
            }
        } else if (version == 6 && payload_len >= 40) {
            if (payload[7] != (uint8_t)target_ttl) {
                payload[7] = (uint8_t)target_ttl;
                modified = 1;
            }
        }
    }

    send_verdict(fd, queue_num, ph->packet_id, modified ? payload : NULL, modified ? payload_len : 0);
}

int main(int argc, char **argv) {
    uint16_t queues[MAX_QUEUES];
    int queue_count = 0;
    const char *pid_path = NULL;

    for (int i = 1; i < argc; i++) {
        if (strcmp(argv[i], "--version") == 0) {
            printf("%d\n", POCKET_TTL_VERSION);
            return 0;
        }
        if (strcmp(argv[i], "--pid") == 0 && i + 1 < argc) {
            pid_path = argv[++i];
            continue;
        }
        long q = strtol(argv[i], NULL, 10);
        if (q <= 0 || q > 65535 || queue_count >= MAX_QUEUES) {
            continue;
        }
        uint16_t queue_num = (uint16_t)q;
        if (queue_is_ipv6(queue_num) || (q > QUEUE_V4_BASE && q <= QUEUE_V4_BASE + 255)) {
            queues[queue_count++] = queue_num;
        }
    }

    if (queue_count == 0) {
        fprintf(stderr, "Usage: %s [--pid path] <queue_num>...\n", argv[0]);
        return 2;
    }

    signal(SIGINT, handle_signal);
    signal(SIGTERM, handle_signal);

    int fd = socket(AF_NETLINK, SOCK_RAW, NETLINK_NETFILTER);
    if (fd < 0) {
        perror("socket");
        return 1;
    }

    int one = 1;
    setsockopt(fd, SOL_NETLINK, NETLINK_NO_ENOBUFS, &one, sizeof(one));
    int rcvbuf = 2 * 1024 * 1024;
    if (setsockopt(fd, SOL_SOCKET, SO_RCVBUFFORCE, &rcvbuf, sizeof(rcvbuf)) < 0) {
        setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &rcvbuf, sizeof(rcvbuf));
    }

    struct sockaddr_nl local;
    memset(&local, 0, sizeof(local));
    local.nl_family = AF_NETLINK;
    local.nl_pid = (uint32_t)getpid();
    if (bind(fd, (struct sockaddr *)&local, sizeof(local)) < 0) {
        perror("bind");
        close(fd);
        return 1;
    }

    for (int i = 0; i < queue_count; i++) {
        uint16_t q = queues[i];
        uint16_t pf = queue_family(q);
        send_cfg_cmd(fd, q, NFQNL_CFG_CMD_UNBIND, pf);
        if (send_cfg_cmd(fd, q, NFQNL_CFG_CMD_BIND, pf) < 0) {
            fprintf(stderr, "failed to bind queue %u for family %u\n", q, pf);
            close(fd);
            return 1;
        }
        if (send_cfg_params(fd, q) < 0) {
            fprintf(stderr, "failed to configure queue %u\n", q);
            close(fd);
            return 1;
        }
    }

    if (pid_path != NULL) {
        FILE *fp = fopen(pid_path, "w");
        if (fp != NULL) {
            fprintf(fp, "%d\n", (int)getpid());
            fclose(fp);
        }
    }

    static uint8_t rx_buf[PKT_BUF_SIZE];
    while (running) {
        ssize_t len = recv(fd, rx_buf, sizeof(rx_buf), 0);
        if (len < 0) {
            if (errno == EINTR || errno == ENOBUFS) continue;
            break;
        }
        size_t remaining = (size_t)len;
        uint8_t *cursor = rx_buf;
        while (remaining >= sizeof(struct nlmsghdr)) {
            struct nlmsghdr *nlh = (struct nlmsghdr *)cursor;
            if (nlh->nlmsg_len < sizeof(struct nlmsghdr) || nlh->nlmsg_len > remaining) {
                break;
            }
            process_message(fd, nlh);
            size_t step = NLMSG_ALIGN(nlh->nlmsg_len);
            if (step > remaining) {
                break;
            }
            cursor += step;
            remaining -= step;
        }
    }

    for (int i = 0; i < queue_count; i++) {
        send_cfg_cmd(fd, queues[i], NFQNL_CFG_CMD_UNBIND, queue_family(queues[i]));
    }
    if (pid_path != NULL) {
        unlink(pid_path);
    }
    close(fd);
    return 0;
}
