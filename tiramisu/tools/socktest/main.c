#include <sys/socket.h>
#include <sys/un.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <sys/stat.h>

int main(int argc, char **argv) {
    if (argc < 4) { fprintf(stderr, "usage: socktest server|client fs|abs NAME\n"); return 2; }
    int server = strcmp(argv[1], "server") == 0;
    int abstract = strcmp(argv[2], "abs") == 0;
    const char *name = argv[3];

    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) { perror("socket"); return 1; }

    struct sockaddr_un addr;
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    size_t off = 0;
    if (abstract) { addr.sun_path[0] = 0; off = 1; }
    strncpy(addr.sun_path + off, name, sizeof(addr.sun_path) - off - 1);
    socklen_t len = (socklen_t)(sizeof(sa_family_t) + off + strlen(name) + (abstract ? 1 : 0));

    if (server) {
        if (!abstract) unlink(name);
        if (bind(fd, (struct sockaddr *)&addr, len) < 0) { perror("bind"); return 1; }
        if (!abstract && chmod(name, 0666) < 0) perror("chmod");
        if (listen(fd, 4) < 0) { perror("listen"); return 1; }
        fprintf(stderr, "listening\n");
        int c = accept(fd, NULL, NULL);
        if (c < 0) { perror("accept"); return 1; }
        write(c, "pong", 4);
        close(c);
        printf("SERVER_OK\n");
        return 0;
    }
    if (connect(fd, (struct sockaddr *)&addr, len) < 0) { perror("connect"); return 1; }
    char buf[8] = {0};
    read(fd, buf, 4);
    printf("CLIENT_OK %s\n", buf);
    return 0;
}
