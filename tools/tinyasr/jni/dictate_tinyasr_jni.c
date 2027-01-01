/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

/*
 * JNI bridge to TinyASR (issue #549), for dev.patrickgold.florisboard.dictate.provider.TinyAsrNative.
 *
 * Text crosses as UTF-8 byte arrays, as in the Bergamot bridge: JNI's own "UTF" is modified UTF-8. A failure is
 * thrown as a RuntimeException with the reason TinyASR gave.
 */

#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>

/* src/lib.rs */
typedef struct {
    uint8_t *data;
    size_t len;
    size_t cap;
    int32_t status;
} dta_text;

enum { DTA_FAILED = 0, DTA_TEXT = 1, DTA_NONE = 2 };

uint32_t dta_version(void);
void dta_text_free(dta_text text);
dta_text dta_load(const char *model, const char *vad, uint32_t threads, void **out);
void dta_free(void *models);
dta_text dta_transcribe(const void *models, const char *language, const char *words, uint32_t beam, const float *pcm, size_t n);
dta_text dta_session(const void *models, const char *language, const char *words, int32_t low_cpu, void **out);
dta_text dta_session_push(void *session, const float *pcm, size_t n);
dta_text dta_session_finish(void *session);
void dta_session_free(void *session);
dta_text dta_lid_load(const char *model, const char *vad, void **out);
dta_text dta_lid_detect(const void *lid, const char *candidates, const float *pcm, size_t n);
void dta_lid_free(void *lid);

#define NATIVE(type, name) JNIEXPORT type JNICALL Java_dev_patrickgold_florisboard_dictate_provider_TinyAsrNative_##name

static void throw_java(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "java/lang/RuntimeException");
    if (type != NULL) (*env)->ThrowNew(env, type, message);
}

/* A NUL-terminated copy; NULL after a failed allocation. */
static char *from_bytes(JNIEnv *env, jbyteArray bytes) {
    jsize length = bytes == NULL ? 0 : (*env)->GetArrayLength(env, bytes);
    char *out = malloc((size_t) length + 1);
    if (out == NULL) return NULL;
    if (length > 0) (*env)->GetByteArrayRegion(env, bytes, 0, length, (jbyte *) out);
    out[length] = '\0';
    return out;
}

/* The first n samples of the array; NULL after a failed allocation. */
static float *from_floats(JNIEnv *env, jfloatArray samples, jint n) {
    float *out = malloc(sizeof(float) * (size_t) (n > 0 ? n : 1));
    if (out != NULL && n > 0) (*env)->GetFloatArrayRegion(env, samples, 0, n, out);
    return out;
}

/* Hands the text over and frees it: an array, NULL for "nothing", or NULL with the exception thrown. */
static jbyteArray give(JNIEnv *env, dta_text text) {
    jbyteArray out = NULL;
    if (text.status == DTA_TEXT) {
        out = (*env)->NewByteArray(env, (jsize) text.len);
        if (out != NULL) (*env)->SetByteArrayRegion(env, out, 0, (jsize) text.len, (const jbyte *) text.data);
    } else if (text.status == DTA_FAILED) {
        char reason[512];
        snprintf(reason, sizeof reason, "%.*s", (int) (text.len < 500 ? text.len : 500), (const char *) text.data);
        /* ThrowNew wants modified UTF-8, and a reason may quote a language code such as "no-Bokmål". */
        for (char *c = reason; *c != '\0'; c++) if ((unsigned char) *c >= 0x80) *c = '?';
        throw_java(env, reason);
    }
    dta_text_free(text);
    return out;
}

NATIVE(jint, version)(JNIEnv *env, jobject self) {
    (void) env; (void) self;
    return (jint) dta_version();
}

/*
 * Puts the calling thread on the fastest cores and returns how many there are (0: unknown, nothing changed). The
 * library's own threads start from this one and inherit it. From TinyASR's header: a step waits for its slowest part,
 * so mixing fast and slow cores is often slower than the fast ones alone.
 */
NATIVE(jint, pinToFastCores)(JNIEnv *env, jobject self) {
    (void) env; (void) self;
    int capacity[CPU_SETSIZE], count = 0, max = 0, fast = 0;
    for (; count < CPU_SETSIZE; count++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", count);
        FILE *file = fopen(path, "r");
        if (file == NULL) break;
        if (fscanf(file, "%d", &capacity[count]) != 1) capacity[count] = 0;
        fclose(file);
        if (capacity[count] > max) max = capacity[count];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < count; i++) {
        if (max > 0 && capacity[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            fast++;
        }
    }
    if (fast > 0 && sched_setaffinity(0, sizeof set, &set) != 0) return 0;
    return fast;
}

/* The handle goes into out[0]; the answer lists the model's languages, one per line. */
NATIVE(jbyteArray, load)(JNIEnv *env, jobject self, jbyteArray model, jbyteArray vad, jint threads, jlongArray out) {
    (void) self;
    char *model_path = from_bytes(env, model), *vad_path = from_bytes(env, vad);
    void *handle = NULL;
    dta_text text = dta_load(model_path, vad_path, (uint32_t) threads, &handle);
    free(model_path);
    free(vad_path);
    jlong value = (jlong) (intptr_t) handle;
    (*env)->SetLongArrayRegion(env, out, 0, 1, &value);
    return give(env, text);
}

NATIVE(void, free)(JNIEnv *env, jobject self, jlong models) {
    (void) env; (void) self;
    dta_free((void *) (intptr_t) models);
}

NATIVE(jbyteArray, transcribe)(JNIEnv *env, jobject self, jlong models, jbyteArray language, jbyteArray words, jint beam,
                               jfloatArray samples, jint n) {
    (void) self;
    char *code = from_bytes(env, language), *list = from_bytes(env, words);
    float *pcm = from_floats(env, samples, n);
    dta_text text = dta_transcribe((const void *) (intptr_t) models, code, list, (uint32_t) beam, pcm, pcm == NULL ? 0 : (size_t) n);
    free(pcm);
    free(list);
    free(code);
    return give(env, text);
}

NATIVE(jlong, session)(JNIEnv *env, jobject self, jlong models, jbyteArray language, jbyteArray words, jboolean low_cpu) {
    (void) self;
    char *code = from_bytes(env, language), *list = from_bytes(env, words);
    void *handle = NULL;
    dta_text text = dta_session((const void *) (intptr_t) models, code, list, low_cpu ? 1 : 0, &handle);
    free(list);
    free(code);
    give(env, text);
    return (jlong) (intptr_t) handle;
}

NATIVE(jbyteArray, sessionPush)(JNIEnv *env, jobject self, jlong session, jfloatArray samples, jint n) {
    (void) self;
    float *pcm = from_floats(env, samples, n);
    dta_text text = dta_session_push((void *) (intptr_t) session, pcm, pcm == NULL ? 0 : (size_t) n);
    free(pcm);
    return give(env, text);
}

NATIVE(jbyteArray, sessionFinish)(JNIEnv *env, jobject self, jlong session) {
    (void) self;
    return give(env, dta_session_finish((void *) (intptr_t) session));
}

NATIVE(void, sessionFree)(JNIEnv *env, jobject self, jlong session) {
    (void) env; (void) self;
    dta_session_free((void *) (intptr_t) session);
}

NATIVE(jlong, lidLoad)(JNIEnv *env, jobject self, jbyteArray model, jbyteArray vad) {
    (void) self;
    char *model_path = from_bytes(env, model), *vad_path = from_bytes(env, vad);
    void *handle = NULL;
    dta_text text = dta_lid_load(model_path, vad_path, &handle);
    free(model_path);
    free(vad_path);
    give(env, text);
    return (jlong) (intptr_t) handle;
}

NATIVE(jbyteArray, lidDetect)(JNIEnv *env, jobject self, jlong lid, jbyteArray candidates, jfloatArray samples, jint n) {
    (void) self;
    char *codes = from_bytes(env, candidates);
    float *pcm = from_floats(env, samples, n);
    dta_text text = dta_lid_detect((const void *) (intptr_t) lid, codes, pcm, pcm == NULL ? 0 : (size_t) n);
    free(pcm);
    free(codes);
    return give(env, text);
}

NATIVE(void, lidFree)(JNIEnv *env, jobject self, jlong lid) {
    (void) env; (void) self;
    dta_lid_free((void *) (intptr_t) lid);
}
