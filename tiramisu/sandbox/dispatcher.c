
#include <string.h>
int part_a(void);
int part_b(void);
int main(int argc, char **argv) {
    if (argc > 1 && strcmp(argv[1], "a") == 0)
        return part_a();
    return part_b();
}
