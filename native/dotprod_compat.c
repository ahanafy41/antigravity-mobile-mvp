#define _GNU_SOURCE
#include <dlfcn.h>
#include <pthread.h>
#include <signal.h>
#include <stdint.h>
#include <string.h>
#include <sys/auxv.h>
#include <time.h>
#include <ucontext.h>
#include <unistd.h>

#ifndef HWCAP_ASIMDDP
#define HWCAP_ASIMDDP (1UL << 20)
#endif

static struct sigaction prev_sa;

static struct fpsimd_context *find_fpsimd(ucontext_t *uc) {
    unsigned char *p = (unsigned char *)uc->uc_mcontext.__reserved;
    unsigned char *end = p + sizeof(uc->uc_mcontext.__reserved);
    while (p + sizeof(struct _aarch64_ctx) <= end) {
        struct _aarch64_ctx *hdr = (struct _aarch64_ctx *)p;
        if (hdr->magic == 0 || hdr->size == 0) break;
        if (hdr->magic == FPSIMD_MAGIC) return (struct fpsimd_context *)p;
        p += hdr->size;
    }
    return NULL;
}

static int emulate_dotprod(uint32_t insn, struct fpsimd_context *fp) {
    int is_vec = ((insn & 0x9F20FC00U) == 0x0E009400U);
    int is_elem = ((insn & 0x9F00F400U) == 0x0F00E000U);
    if (!is_vec && !is_elem) return 0;

    int q = (insn >> 30) & 1;
    int u = (insn >> 29) & 1;
    int rm = (insn >> 16) & 0x1F;
    int rn = (insn >> 5) & 0x1F;
    int rd = insn & 0x1F;
    int lanes = q ? 4 : 2;
    int elem_idx = 0;
    if (is_elem) {
        int h = (insn >> 11) & 1;
        int l = (insn >> 21) & 1;
        elem_idx = (h << 1) | l;
        rm &= 0x0F;
    }

    uint8_t nbytes[16], mbytes[16];
    uint32_t dwords[4];
    memcpy(nbytes, &fp->vregs[rn], 16);
    memcpy(mbytes, &fp->vregs[rm], 16);
    memcpy(dwords, &fp->vregs[rd], 16);

    for (int i = 0; i < lanes; i++) {
        int32_t sum = 0;
        int mb = is_elem ? (elem_idx * 4) : (i * 4);
        for (int k = 0; k < 4; k++) {
            if (u) sum += (int32_t)((uint32_t)nbytes[i * 4 + k] * (uint32_t)mbytes[mb + k]);
            else   sum += (int32_t)((int8_t)nbytes[i * 4 + k]) * (int32_t)((int8_t)mbytes[mb + k]);
        }
        dwords[i] += (uint32_t)sum;
    }
    if (!q) { dwords[2] = 0; dwords[3] = 0; }
    memcpy(&fp->vregs[rd], dwords, 16);
    return 1;
}

static void sigill_handler(int sig, siginfo_t *si, void *ctx) {
    ucontext_t *uc = (ucontext_t *)ctx;
    uint32_t insn = *(uint32_t *)(uintptr_t)uc->uc_mcontext.pc;
    struct fpsimd_context *fp = find_fpsimd(uc);
    if (fp && emulate_dotprod(insn, fp)) {
        uc->uc_mcontext.pc += 4;
        return;
    }
    if ((prev_sa.sa_flags & SA_SIGINFO) && prev_sa.sa_sigaction && prev_sa.sa_sigaction != sigill_handler) {
        prev_sa.sa_sigaction(sig, si, ctx);
        return;
    }
    signal(SIGILL, SIG_DFL);
}

static void ensure_sigill_installed(void) {
    struct sigaction cur;
    if (sigaction(SIGILL, NULL, &cur) == 0 && cur.sa_sigaction == sigill_handler) return;
    if (cur.sa_sigaction != sigill_handler) prev_sa = cur;
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = sigill_handler;
    sa.sa_flags = SA_SIGINFO | SA_ONSTACK | SA_RESTART;
    sigemptyset(&sa.sa_mask);
    sigaction(SIGILL, &sa, NULL);
}

static void *watchdog_thread(void *arg) {
    (void)arg;
    struct timespec fast = {0, 1000000};
    struct timespec slow = {0, 50000000};
    for (int i = 0; i < 3000; i++) {
        ensure_sigill_installed();
        nanosleep(&fast, NULL);
    }
    for (;;) {
        ensure_sigill_installed();
        nanosleep(&slow, NULL);
    }
    return NULL;
}

unsigned long getauxval(unsigned long type) {
    static unsigned long (*real_getauxval)(unsigned long) = NULL;
    if (!real_getauxval) real_getauxval = dlsym(RTLD_NEXT, "getauxval");
    unsigned long v = real_getauxval ? real_getauxval(type) : 0;
    if (type == AT_HWCAP) v |= HWCAP_ASIMDDP;
    return v;
}

int pthread_create(pthread_t *thread, const pthread_attr_t *attr,
                   void *(*start_routine)(void *), void *arg) {
    static int (*real_pthread_create)(pthread_t *, const pthread_attr_t *,
                                      void *(*)(void *), void *) = NULL;
    if (!real_pthread_create) real_pthread_create = dlsym(RTLD_NEXT, "pthread_create");
    ensure_sigill_installed();
    return real_pthread_create(thread, attr, start_routine, arg);
}

__attribute__((constructor))
static void init_dotprod_compat(void) {
    ensure_sigill_installed();
    pthread_t tid;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
    pthread_create(&tid, &attr, watchdog_thread, NULL);
    pthread_attr_destroy(&attr);
}
