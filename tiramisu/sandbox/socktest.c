#include <stdio.h>
#include <string.h>
#include <arpa/inet.h>
#include <sys/socket.h>
#include <unistd.h>
#include <errno.h>

int main(void) {
    errno = 0;
    int lfd = socket(AF_INET6, SOCK_STREAM, 0);
    printf("listener fd=%d errno=%d\n", lfd, errno);
    if (lfd < 0) return 1;
    int zero = 0;
    int rc = setsockopt(lfd, IPPROTO_IPV6, IPV6_V6ONLY, &zero, sizeof zero);
    printf("v6only rc=%d errno=%d\n", rc, errno);
    struct sockaddr_in6 a; memset(&a, 0, sizeof a);
    a.sin6_family = AF_INET6;
    rc = bind(lfd, (struct sockaddr *)&a, sizeof a);
    printf("bind rc=%d errno=%d\n", rc, errno);
    rc = listen(lfd, 8);
    printf("listen rc=%d errno=%d\n", rc, errno);
    socklen_t l = sizeof a;
    getsockname(lfd, (struct sockaddr *)&a, &l);
    int port = ntohs(a.sin6_port);
    printf("port=%d\n", port);

    struct sockaddr_in c; memset(&c, 0, sizeof c);
    c.sin_family = AF_INET;
    c.sin_port = htons(port);
    c.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    int cfd = socket(AF_INET, SOCK_STREAM, 0);
    rc = connect(cfd, (struct sockaddr *)&c, sizeof c);
    printf("connect rc=%d errno=%d\n", rc, errno);

    int nfd = accept(lfd, 0, 0);
    printf("accept fd=%d errno=%d\n", nfd, errno);
    if (nfd >= 0) {
        struct sockaddr sa; memset(&sa, 0, sizeof sa);
        l = sizeof sa;
        getsockname(nfd, &sa, &l);
        printf("child family=%d len=%d\n", sa.sa_family, l);
        int fam = AF_INET;
        errno = 0;
        rc = setsockopt(nfd, IPPROTO_IPV6, 1                    , &fam, sizeof fam);
        printf("addrform rc=%d errno=%d\n", rc, errno);
    }
    return 0;
}
