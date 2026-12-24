#include <jni.h>

JNIEXPORT jint JNICALL
Java_com_aemobi_MainActivity_nativeProbe(JNIEnv *env, jclass clazz) {
    return 42;
}
