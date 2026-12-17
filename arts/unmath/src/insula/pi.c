#include <math.h>
#include <mpfr.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

// keep the 3, leave out the point. both bounds must agree on every digit.
int main(int argc, char **argv) {
    if (argc != 2) return 1;
    long n = atol(argv[1]);
    if (n < 1 || n > 100000000) return 1;
    mpfr_t pi;
    mpfr_init2(pi, (mpfr_prec_t)ceil(n * log2(10.0)) + 128);
    mpfr_const_pi(pi, MPFR_RNDN);
    mpfr_exp_t a, b;
    mpfr_nextbelow(pi);
    char *lo = mpfr_get_str(NULL, &a, 10, n, pi, MPFR_RNDZ);
    mpfr_nextabove(pi);
    mpfr_nextabove(pi);
    char *hi = mpfr_get_str(NULL, &b, 10, n, pi, MPFR_RNDZ);
    if (a != 1 || b != 1 || strcmp(lo, hi)) return 2;
    size_t written = fwrite(lo, 1, n, stdout);
    mpfr_free_str(lo);
    mpfr_free_str(hi);
    mpfr_clear(pi);
    mpfr_free_cache();
    return written != (size_t)n || fflush(stdout) != 0;
}
