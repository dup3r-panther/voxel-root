
#include <linux/module.h>
#include <linux/kernel.h>
#include <linux/slab.h>
#include <linux/cred.h>
#include <net/tcp.h>
#include <net/ipv6.h>

const volatile long geo[] = {
	sizeof(struct tcp6_sock),
	offsetof(struct tcp6_sock, inet6),
	offsetof(struct tcp6_sock, inet6.pktoptions),
	offsetof(struct tcp6_sock, inet6.rxpmtu),
	offsetof(struct tcp6_sock, inet6.opt),
	sizeof(struct tcp_sock),
	sizeof(struct sock),
	sizeof(struct cred),
	offsetof(struct cred, usage),
	offsetof(struct cred, uid),
	offsetof(struct cred, fsuid),
};

MODULE_LICENSE("GPL");
