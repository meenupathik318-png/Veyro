/* Hears one word. Sound -> 32 mel bands -> Google's speech embedding network -> a small classifier trained on "Veyro".
 * The network is computed as a stream: every 80 ms only the new part is worked out, which makes it light enough to run all day.
 * No library needed. Model file: see tools/wake/export.py. */
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#define HOP 1280
#define FFT 512
#define MEL 32
#define KEEP 8
#define EMB 96
#define LAYERS 20
#define MAXT 8

typedef struct { int kt, kf, in, out, pt, pf, f; float *w, *b, *mem; } Layer; /* pt, pf: pooling after it; f: bands coming in; mem: the kt-1 frames before */
static Layer L[LAYERS];
static float window_[FFT], mel_[(FFT / 2 + 1) * MEL], tw[FFT];
static int lo[MEL], hi[MEL];
static float *mean_, *scale_, *h1, *h1b, *h2, h2b, *talk, talkb;
static int hidden, ready;
static float tail[480], past[KEEP][EMB], now_[KEEP * EMB]; /* now_: the last 0.64 seconds as the classifier sees them */
static int filled;

static const int SHAPE[LAYERS][6] = { /* kt kf in out pool_t pool_f */
    {3,3,1,24,1,1},{1,3,24,24,1,1},{3,1,24,24,2,2},{1,3,24,48,1,1},{3,1,48,48,1,1},{1,3,48,48,1,1},{3,1,48,48,1,2},{1,3,48,72,1,1},{3,1,72,72,1,1},{1,3,72,72,1,1},
    {3,1,72,72,2,2},{1,3,72,96,1,1},{3,1,96,96,1,1},{1,3,96,96,1,1},{3,1,96,96,1,2},{1,3,96,96,1,1},{3,1,96,96,1,1},{1,3,96,96,1,1},{3,1,96,96,2,2},{3,1,96,96,1,1}};

void wake_reset(void) {
    for (int i = 0; i < LAYERS; i++) if (L[i].mem) memset(L[i].mem, 0, sizeof(float) * (L[i].kt - 1) * L[i].f * L[i].in);
    memset(tail, 0, sizeof tail); memset(past, 0, sizeof past); memset(now_, 0, sizeof now_); filled = 0;
}

/* int16 weights, one scale per tensor */
static float *take(const uint8_t **p, const uint8_t *end, int n) {
    float s; if (*p + 4 + n * 2 > end) return NULL;
    memcpy(&s, *p, 4); *p += 4;
    float *o = malloc(sizeof(float) * n); if (!o) return NULL;
    for (int i = 0; i < n; i++) { int16_t v; memcpy(&v, *p + i * 2, 2); o[i] = v * s; }
    *p += n * 2; return o;
}
/* int8 weights, one scale for each of the ch groups: neighbours (by = 1) or every ch-th number (by = 0) */
static float *take8(const uint8_t **p, const uint8_t *end, int n, int ch, int by) {
    if (*p + ch * 4 + n > end) return NULL;
    float *o = malloc(sizeof(float) * n), *s = malloc(sizeof(float) * ch); if (!o || !s) return NULL;
    memcpy(s, *p, ch * 4); *p += ch * 4;
    for (int i = 0; i < n; i++) o[i] = (int8_t)(*p)[i] * s[by ? i / (n / ch) : i % ch];
    *p += n; free(s); return o;
}
int wake_init(const uint8_t *d, int len) {
    if (ready) return 1;
    const uint8_t *p = d, *end = d + len; float *t;
    if (len < 8 || memcmp(d, "VEY3", 4)) return 0;
    memcpy(&hidden, d + 4, 4); p += 8;
    if (hidden < 1 || hidden > 512) return 0;
    if (!(t = take(&p, end, FFT))) return 0; memcpy(window_, t, sizeof window_); free(t);
    if (!(t = take(&p, end, (FFT / 2 + 1) * MEL))) return 0; memcpy(mel_, t, sizeof mel_); free(t);
    for (int m = 0; m < MEL; m++) { lo[m] = FFT / 2; hi[m] = 0; for (int k = 0; k <= FFT / 2; k++) if (mel_[k * MEL + m] != 0) { if (k < lo[m]) lo[m] = k; if (k > hi[m]) hi[m] = k; } }
    for (int i = 0; i < FFT / 2; i++) { tw[2 * i] = cosf(-2 * (float)M_PI * i / FFT); tw[2 * i + 1] = sinf(-2 * (float)M_PI * i / FFT); }
    int f = MEL;
    for (int i = 0; i < LAYERS; i++) {
        Layer *l = &L[i]; const int *s = SHAPE[i];
        l->kt = s[0]; l->kf = s[1]; l->in = s[2]; l->out = s[3]; l->pt = s[4]; l->pf = s[5]; l->f = f;
        l->w = take8(&p, end, l->kt * l->kf * l->in * l->out, l->out, 0); l->b = take(&p, end, l->out);
        l->mem = calloc((l->kt - 1) * f * l->in + 1, sizeof(float));
        if (!l->w || !l->b || !l->mem) return 0;
        f /= l->pf;
    }
    mean_ = take(&p, end, KEEP * EMB); scale_ = take(&p, end, KEEP * EMB); h1 = take8(&p, end, KEEP * EMB * hidden, hidden, 1); h1b = take(&p, end, hidden); h2 = take(&p, end, hidden); t = take(&p, end, 1);
    if (!mean_ || !scale_ || !h1 || !h1b || !h2 || !t) return 0;
    h2b = t[0]; free(t);
    talk = take(&p, end, 2 * EMB); t = take(&p, end, 1); if (!talk || !t) return 0;
    talkb = t[0]; free(t); wake_reset(); return ready = 1;
}

static void fft(float *a) { /* in place, FFT complex values */
    for (int i = 1, j = 0; i < FFT; i++) { int bit = FFT >> 1; for (; j & bit; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { float r = a[2*i], m = a[2*i+1]; a[2*i] = a[2*j]; a[2*i+1] = a[2*j+1]; a[2*j] = r; a[2*j+1] = m; } }
    for (int n = 2; n <= FFT; n <<= 1) { int h = n / 2, step = FFT / n; for (int i = 0; i < FFT; i += n) for (int k = 0; k < h; k++) {
        float wr = tw[2*k*step], wi = tw[2*k*step+1], *u = a + 2*(i+k), *v = a + 2*(i+k+h), r = v[0]*wr - v[1]*wi, m = v[0]*wi + v[1]*wr; v[0] = u[0]-r; v[1] = u[1]-m; u[0] += r; u[1] += m; } }
}

/* 1280 new samples (as int16 values) -> 8 rows of 32 bands */
static void bands(const float *pcm, float *out) {
    float x[HOP + 480], a[2 * FFT], top = -1e30f;
    memcpy(x, tail, sizeof tail); memcpy(x + 480, pcm, sizeof(float) * HOP); memcpy(tail, x + HOP, sizeof tail);
    for (int t = 0; t < MAXT; t++) {
        for (int i = 0; i < FFT; i++) { a[2*i] = x[t*160+i] * window_[i]; a[2*i+1] = 0; }
        fft(a);
        for (int m = 0; m < MEL; m++) { float s = 0; for (int k = lo[m]; k <= hi[m]; k++) s += (a[2*k]*a[2*k] + a[2*k+1]*a[2*k+1]) * mel_[k*MEL+m]; s = 10 * log10f(s < 1e-10f ? 1e-10f : s); if (s > top) top = s; out[t*MEL+m] = s; }
    }
    for (int i = 0; i < MAXT * MEL; i++) out[i] = (out[i] < top - 80 ? top - 80 : out[i]) / 10 + 2;
}

static void embed(const float *in, float *out) {
    static float A[(MAXT + 2) * MEL * EMB], B[MAXT * MEL * EMB];
    int T = MAXT, F = MEL; memcpy(B, in, sizeof(float) * T * F);
    for (int i = 0; i < LAYERS; i++) {
        Layer *l = &L[i]; int C = l->in, O = l->out, back = l->kt - 1, row = F * C, pad = l->kf / 2;
        memcpy(A, l->mem, sizeof(float) * back * row); memcpy(A + back * row, B, sizeof(float) * T * row);
        if (back) memcpy(l->mem, A + T * row, sizeof(float) * back * row);
        for (int t = 0; t < T; t++) for (int f = 0; f < F; f++) {
            float acc[EMB]; memcpy(acc, l->b, sizeof(float) * O);
            for (int kt = 0; kt < l->kt; kt++) for (int kf = 0; kf < l->kf; kf++) {
                int ff = f + kf - pad; if (ff < 0 || ff >= F) continue;
                const float *x = A + (t + kt) * row + ff * C, *w = l->w + (kt * l->kf + kf) * C * O;
                for (int c = 0; c < C; c++) { float v = x[c]; const float *wc = w + c * O; for (int o = 0; o < O; o++) acc[o] += v * wc[o]; }
            }
            float *y = B + (t * F + f) * O;
            if (i < LAYERS - 1) for (int o = 0; o < O; o++) { float v = acc[o] < 0 ? acc[o] * 0.2f : acc[o]; y[o] = v < -0.4f ? -0.4f : v; } else memcpy(y, acc, sizeof(float) * O);
        }
        if (l->pt > 1 || l->pf > 1) {
            int t2 = T / l->pt, f2 = F / l->pf;
            for (int t = 0; t < t2; t++) for (int f = 0; f < f2; f++) { float m[EMB]; for (int o = 0; o < O; o++) m[o] = -1e30f;
                for (int a = 0; a < l->pt; a++) for (int b = 0; b < l->pf; b++) { const float *x = B + ((t*l->pt+a)*F + f*l->pf+b)*O; for (int o = 0; o < O; o++) if (x[o] > m[o]) m[o] = x[o]; }
                memcpy(B + (t * f2 + f) * O, m, sizeof(float) * O); }
            T = t2; F = f2;
        }
    }
    memcpy(out, B, sizeof(float) * EMB);
}

void wake_embed(const float *pcm, float *out) { float m[MAXT * MEL]; bands(pcm, m); embed(m, out); }

float wake_feed(const float *pcm) {
    if (!ready) return -20;
    memmove(past[0], past[1], sizeof(float) * (KEEP - 1) * EMB);
    wake_embed(pcm, past[KEEP - 1]);
    if (++filled < KEEP + 9) return -20; /* the first second only fills the memory */
    float s = h2b, *n = now_; const float *x = past[0];
    for (int i = 0; i < KEEP * EMB; i++) n[i] = (x[i] - mean_[i]) * scale_[i];
    for (int h = 0; h < hidden; h++) { float a = h1b[h]; const float *w = h1 + h * KEEP * EMB; for (int i = 0; i < KEEP * EMB; i++) a += n[i] * w[i]; if (a > 0) s += a * h2[h]; }
    return s;                                    /* above 0: more likely than not */
}

/* The last 0.64 seconds as one direction in space, to compare voices with. */
void wake_mark(float *out) {
    float s = 1e-9f; for (int i = 0; i < KEEP * EMB; i++) s += now_[i] * now_[i];
    s = 1 / sqrtf(s); for (int i = 0; i < KEEP * EMB; i++) out[i] = now_[i] * s;
}
/* How much it sounds like one of these marks: 1 is the same. */
float wake_like(const float *marks, int count) {
    float s = 1e-9f, best = -1; for (int i = 0; i < KEEP * EMB; i++) s += now_[i] * now_[i];
    s = 1 / sqrtf(s);
    for (int k = 0; k < count; k++) { float d = 0; const float *m = marks + k * KEEP * EMB; for (int i = 0; i < KEEP * EMB; i++) d += m[i] * now_[i]; if (d * s > best) best = d * s; }
    return best;
}

/* Is somebody speaking at this moment, whatever they say? From the same network, after the last wake_feed. */
float wake_speech(void) {
    if (!ready || filled < 2) return 0;
    float s = talkb;
    for (int i = 0; i < EMB; i++) s += talk[i] * past[KEEP - 1][i] + talk[EMB + i] * past[KEEP - 2][i];
    return 1 / (1 + expf(-s));
}

#ifdef __ANDROID__
#include <jni.h>
JNIEXPORT jboolean JNICALL Java_in_veyro_app_Wake_init(JNIEnv *e, jclass c, jbyteArray a) { (void)c; jsize n = (*e)->GetArrayLength(e, a); jbyte *b = (*e)->GetByteArrayElements(e, a, NULL); int ok = b && wake_init((const uint8_t *)b, n); if (b) (*e)->ReleaseByteArrayElements(e, a, b, JNI_ABORT); return ok ? JNI_TRUE : JNI_FALSE; }
JNIEXPORT void JNICALL Java_in_veyro_app_Wake_reset(JNIEnv *e, jclass c) { (void)e; (void)c; wake_reset(); }
JNIEXPORT jfloat JNICALL Java_in_veyro_app_Wake_feed(JNIEnv *e, jclass c, jshortArray a) { (void)c; jshort b[HOP]; float x[HOP]; if ((*e)->GetArrayLength(e, a) < HOP) return 0; (*e)->GetShortArrayRegion(e, a, 0, HOP, b); for (int i = 0; i < HOP; i++) x[i] = b[i]; return wake_feed(x); }
JNIEXPORT void JNICALL Java_in_veyro_app_Wake_mark(JNIEnv *e, jclass c, jfloatArray a) { (void)c; float m[KEEP * EMB]; if ((*e)->GetArrayLength(e, a) < KEEP * EMB) return; wake_mark(m); (*e)->SetFloatArrayRegion(e, a, 0, KEEP * EMB, m); }
JNIEXPORT jfloat JNICALL Java_in_veyro_app_Wake_like(JNIEnv *e, jclass c, jfloatArray a) { (void)c; jsize n = (*e)->GetArrayLength(e, a) / (KEEP * EMB); if (n < 1) return -1; jfloat *m = (*e)->GetPrimitiveArrayCritical(e, a, NULL); float r = m ? wake_like(m, n) : -1; if (m) (*e)->ReleasePrimitiveArrayCritical(e, a, m, JNI_ABORT); return r; }
JNIEXPORT jfloat JNICALL Java_in_veyro_app_Wake_speech(JNIEnv *e, jclass c) { (void)e; (void)c; return wake_speech(); }
#endif
