#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

/* ARM64: mov w0, #42 ; ret */
static const uint32_t CODE[] = {0x52800540u, 0xD65F03C0u};

static int fail(const char *what) {
    printf("FAIL %s: %s (%d)\n", what, strerror(errno), errno);
    return 1;
}

static int run(void *p) {
    __builtin___clear_cache((char *)p, (char *)p + sizeof(CODE));
    int (*f)(void) = (int (*)(void))p;
    int r = f();
    printf(r == 42 ? "OK\n" : "FAIL result %d\n", r);
    return r != 42;
}

static int anon_test(int rwx) {
    int prot = PROT_READ | PROT_WRITE | (rwx ? PROT_EXEC : 0);
    void *p = mmap(NULL, 4096, prot, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (p == MAP_FAILED) return fail("mmap");
    memcpy(p, CODE, sizeof(CODE));
    if (!rwx && mprotect(p, 4096, PROT_READ | PROT_EXEC))
        return fail("mprotect");
    return run(p);
}

static int file_test(const char *path, int modify) {
    static uint32_t page[1024];
    memcpy(page, CODE, sizeof(CODE));
    int fd = open(path, O_CREAT | O_TRUNC | O_RDWR, 0600);
    if (fd < 0) return fail("open");
    if (write(fd, page, sizeof(page)) != (ssize_t)sizeof(page))
        return fail("write");
    int prot = modify ? PROT_READ | PROT_WRITE : PROT_READ | PROT_EXEC;
    void *p = mmap(NULL, 4096, prot, MAP_PRIVATE, fd, 0);
    close(fd);
    if (p == MAP_FAILED) return fail("mmap");
    if (modify) {
        ((uint32_t *)p)[2] = 1;
        if (mprotect(p, 4096, PROT_READ | PROT_EXEC))
            return fail("mprotect");
    }
    return run(p);
}

int main(int argc, char **argv) {
    setvbuf(stdout, NULL, _IONBF, 0);
    const char *cmd = argc > 1 ? argv[1] : "info";
    const char *arg = argc > 2 ? argv[2] : "";

    if (!strcmp(cmd, "sleep")) {
        sleep(600);
        return 0;
    }
    if (!strcmp(cmd, "jit")) return anon_test(0);
    if (!strcmp(cmd, "rwx")) return anon_test(1);
    if (!strcmp(cmd, "map")) return file_test(arg, 0);
    if (!strcmp(cmd, "mapmod")) return file_test(arg, 1);
    if (!strcmp(cmd, "dlopen")) {
        if (!dlopen(arg, RTLD_NOW)) {
            printf("FAIL %s\n", dlerror());
            return 1;
        }
        printf("OK\n");
        return 0;
    }

    char exe[512] = {0};
    if (readlink("/proc/self/exe", exe, sizeof(exe) - 1) < 0)
        return fail("readlink");
    printf("OK exe=%s\n", exe);
    return 0;
}
