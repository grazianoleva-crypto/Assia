#include <jni.h>
#include <stdbool.h>
#include <string.h>
#include <ctype.h>
/* Native C portion: normalized phrase match, not speech-to-text. */
static void normalize(const char *in, char *out, size_t capacity) {
    size_t n = 0; bool space = true;
    for (; *in && n + 1 < capacity; ++in) {
        unsigned char c = (unsigned char)*in;
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
            if (!space) { out[n++] = ' '; space = true; }
        } else { out[n++] = (char)(c < 128 ? tolower(c) : c); space = false; }
    }
    if (n && out[n-1] == ' ') --n;
    out[n] = 0;
}
JNIEXPORT jboolean JNICALL Java_com_example_assia_KeywordEngine_matches(JNIEnv *env, jclass type, jstring heard, jstring keyword) {
    (void)type;
    if (!heard || !keyword) return JNI_FALSE;
    const char *a = (*env)->GetStringUTFChars(env, heard, NULL);
    const char *b = (*env)->GetStringUTFChars(env, keyword, NULL);
    if (!a || !b) { if (a) (*env)->ReleaseStringUTFChars(env, heard, a); if (b) (*env)->ReleaseStringUTFChars(env, keyword, b); return JNI_FALSE; }
    char normalized_heard[4096], normalized_keyword[512];
    normalize(a, normalized_heard, sizeof normalized_heard);
    normalize(b, normalized_keyword, sizeof normalized_keyword);
    size_t k = strlen(normalized_keyword);
    bool match = false;
    if (k) {
        const char *at = normalized_heard;
        while ((at = strstr(at, normalized_keyword)) != NULL) {
            bool left = at == normalized_heard || at[-1] == ' ';
            bool right = at[k] == 0 || at[k] == ' ';
            if (left && right) { match = true; break; }
            ++at;
        }
    }
    (*env)->ReleaseStringUTFChars(env, heard, a);
    (*env)->ReleaseStringUTFChars(env, keyword, b);
    return match ? JNI_TRUE : JNI_FALSE;
}
