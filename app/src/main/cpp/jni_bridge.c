// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <stdbool.h>
#include <android/log.h>
#include "wc-api.h"

#define LOG_TAG "WcJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/* ── Helpers ─────────────────────────────────────────────── */

static jstring char_ptr_ptr_to_jstring(JNIEnv *env, char **ptr) {
    if (ptr == NULL || *ptr == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    jstring result = (*env)->NewStringUTF(env, *ptr);
    free_string(ptr);
    return result;
}

static const char *jstring_to_cstr(JNIEnv *env, jstring jstr) {
    if (jstr == NULL) return NULL;
    return (*env)->GetStringUTFChars(env, jstr, NULL);
}

static void release_cstr(JNIEnv *env, jstring jstr, const char *cstr) {
    if (jstr != NULL && cstr != NULL) {
        (*env)->ReleaseStringUTFChars(env, jstr, cstr);
    }
}

/* ── Cache lifecycle ─────────────────────────────────────── */

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_newCache(
    JNIEnv *env, jobject thiz,
    jboolean https, jstring baseUrl, jint port, jstring version,
    jlong maxPrjs, jlong maxBoms, jlong maxPtypes
) {
    const char *url = jstring_to_cstr(env, baseUrl);
    const char *ver = jstring_to_cstr(env, version);

    /* strdup: Rust's convert_config() takes ownership of these pointers
       via CString::from_raw(), so we must not pass JNI-managed memory. */
    ConfigFfi config;
    config.https = (bool)https;
    config.base_url = strdup(url);
    config.port = (uint32_t)port;
    config.version = strdup(ver);

    DataCache **cache = new_cache(&config, (uintptr_t)maxPrjs, (uintptr_t)maxBoms, (uintptr_t)maxPtypes);

    release_cstr(env, baseUrl, url);
    release_cstr(env, version, ver);

    return (jlong)(intptr_t)cache;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_initCache(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)init_cache(cache);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freeCache(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)free_cache(cache);
}

/* ── Authentication ──────────────────────────────────────── */

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheLogin(
    JNIEnv *env, jobject thiz, jlong cachePtr,
    jstring user, jstring pass
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *u = jstring_to_cstr(env, user);
    const char *p = jstring_to_cstr(env, pass);

    jboolean result = (jboolean)cache_login(cache, u, p);

    release_cstr(env, user, u);
    release_cstr(env, pass, p);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheLoginWithTtl(
    JNIEnv *env, jobject thiz, jlong cachePtr,
    jstring user, jstring pass, jlong ttlSeconds
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *u = jstring_to_cstr(env, user);
    const char *p = jstring_to_cstr(env, pass);

    jboolean result = (jboolean)cache_login_with_ttl(cache, u, p, (int64_t)ttlSeconds);

    release_cstr(env, user, u);
    release_cstr(env, pass, p);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheIsTokenExpired(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)cache_is_token_expired(cache);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetTokenRemainingSeconds(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jlong)cache_get_token_remaining_seconds(cache);
}

/* ── Cache status & sync ─────────────────────────────────── */

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetStatus(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)cache_get_status(cache);
}

JNIEXPORT void JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheUpdateLocal(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    cache_update_local(cache);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheDumpToFile(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring filepath
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *path = jstring_to_cstr(env, filepath);
    jboolean result = (jboolean)cache_dump_to_file(cache, path);
    release_cstr(env, filepath, path);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheLoadFromFile(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring filepath
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *path = jstring_to_cstr(env, filepath);
    jboolean result = (jboolean)cache_load_from_file(cache, path);
    release_cstr(env, filepath, path);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheCheckSyncNeeded(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)cache_check_sync_needed(cache);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSyncIncremental(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jboolean)cache_sync_incremental(cache);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetLastSyncTime(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    return (jlong)cache_get_last_sync_time(cache);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_apiCheckServer(
    JNIEnv *env, jobject thiz,
    jboolean https, jstring baseUrl, jint port, jstring version
) {
    const char *url = jstring_to_cstr(env, baseUrl);
    const char *ver = jstring_to_cstr(env, version);

    /* strdup: Rust's convert_config() takes ownership of these pointers
       via CString::from_raw(), so we must not pass JNI-managed memory. */
    ConfigFfi config;
    config.https = (bool)https;
    config.base_url = strdup(url);
    config.port = (uint32_t)port;
    config.version = strdup(ver);

    jboolean result = (jboolean)api_check_server(&config);

    release_cstr(env, baseUrl, url);
    release_cstr(env, version, ver);
    return result;
}

/* ── Search ──────────────────────────────────────────────── */

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSearchPtypePartMpn(
    JNIEnv *env, jobject thiz, jlong cachePtr,
    jstring ptype, jstring query
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *pt = jstring_to_cstr(env, ptype);
    const char *q = jstring_to_cstr(env, query);

    /* cache_search_ptype_part_mpn uses vec_to_dptr (single-boxed Part*).
       Downstream getters expect Part** (double-boxed).  We store &parts[i]
       so that each jlong holds a Part** pointing into the outer array.
       The outer array must NOT be freed here — it stays alive until each
       element is freed individually via freePart(). */
    Part **parts = NULL;
    uintptr_t len = cache_search_ptype_part_mpn(cache, pt, q, &parts);

    release_cstr(env, ptype, pt);
    release_cstr(env, query, q);

    if (parts == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)len);
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        buf[i] = (jlong)(intptr_t)&parts[i];
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    return result;
}

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSearchAllPartMpn(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring query
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *q = jstring_to_cstr(env, query);

    /* cache_search_all_part_mpn uses vec_to_tptr (double-boxed Part**),
       so downstream Part getters work correctly. */
    Part ***parts = NULL;
    uintptr_t len = cache_search_all_part_mpn(cache, q, &parts);

    release_cstr(env, query, q);

    if (parts == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)len);
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        buf[i] = (jlong)(intptr_t)parts[i];
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    /* Free the outer array only; individual Part** freed via freePart() */
    free(parts);

    return result;
}

JNIEXPORT jobjectArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSearchPtype(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring query
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *q = jstring_to_cstr(env, query);

    char **ptypes = NULL;
    uintptr_t len = cache_search_ptype(cache, q, &ptypes);

    release_cstr(env, query, q);

    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    if (ptypes == NULL || len == 0) {
        return (*env)->NewObjectArray(env, 0, stringClass, NULL);
    }

    jobjectArray result = (*env)->NewObjectArray(env, (jsize)len, stringClass, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        if (ptypes[i] != NULL) {
            jstring s = (*env)->NewStringUTF(env, ptypes[i]);
            (*env)->SetObjectArrayElement(env, result, (jsize)i, s);
            (*env)->DeleteLocalRef(env, s);
        }
    }

    free_string_vec(ptypes, len);

    return result;
}

JNIEXPORT jobjectArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetPartTypeNames(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;

    char **ptypes = NULL;
    uintptr_t len = cache_get_part_type_names(cache, &ptypes);

    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    if (ptypes == NULL || len == 0) {
        return (*env)->NewObjectArray(env, 0, stringClass, NULL);
    }

    jobjectArray result = (*env)->NewObjectArray(env, (jsize)len, stringClass, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        if (ptypes[i] != NULL) {
            jstring s = (*env)->NewStringUTF(env, ptypes[i]);
            (*env)->SetObjectArrayElement(env, result, (jsize)i, s);
            (*env)->DeleteLocalRef(env, s);
        }
    }

    free_string_vec(ptypes, len);

    return result;
}

/* ── Part getters ────────────────────────────────────────── */

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetIpn(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jlong)part_get_ipn(part);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetMpn(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    char **mpn = part_get_mpn(part);
    return char_ptr_ptr_to_jstring(env, mpn);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetMfg(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    char **mfg = part_get_mfg(part);
    return char_ptr_ptr_to_jstring(env, mfg);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetPtype(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    char **pt = part_get_ptype(part);
    return char_ptr_ptr_to_jstring(env, pt);
}

JNIEXPORT jint JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetStatus(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jint)part_get_status(part);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetQ(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jlong)part_get_q(part);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetTimeCreated(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jlong)part_get_time_created(part);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetTimeModified(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jlong)part_get_time_modified(part);
}

JNIEXPORT jint JNICALL
Java_com_slanttech_warecache_data_WcNative_partDistGetLen(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jint)part_dist_get_len(part);
}

JNIEXPORT jobjectArray JNICALL
Java_com_slanttech_warecache_data_WcNative_partDistGetNames(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    uintptr_t len = part_dist_get_len(part);

    jclass stringClass = (*env)->FindClass(env, "java/lang/String");

    if (len == 0) {
        return (*env)->NewObjectArray(env, 0, stringClass, NULL);
    }

    char **names = part_dist_get_names(part);
    if (names == NULL) {
        return (*env)->NewObjectArray(env, 0, stringClass, NULL);
    }

    /* part_dist_get_names returns a char** (double-pointer to a single string).
       We return it as a single string and parse distributor names in Kotlin. */
    jstring s = char_ptr_ptr_to_jstring(env, names);
    jobjectArray result = (*env)->NewObjectArray(env, 1, stringClass, NULL);
    (*env)->SetObjectArrayElement(env, result, 0, s);
    (*env)->DeleteLocalRef(env, s);

    return result;
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetDistPn(
    JNIEnv *env, jobject thiz, jlong partPtr, jstring distName
) {
    Part **part = (Part **)(intptr_t)partPtr;
    const char *name = jstring_to_cstr(env, distName);
    char **pn = part_get_dist_pn(part, name);
    release_cstr(env, distName, name);
    return char_ptr_ptr_to_jstring(env, pn);
}

JNIEXPORT jint JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetDistPbLen(
    JNIEnv *env, jobject thiz, jlong partPtr, jstring distName
) {
    Part **part = (Part **)(intptr_t)partPtr;
    const char *name = jstring_to_cstr(env, distName);
    uintptr_t len = part_get_dist_pb_len(part, name);
    release_cstr(env, distName, name);
    return (jint)len;
}

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_partDistGetPbQuantities(
    JNIEnv *env, jobject thiz, jlong partPtr, jstring distName
) {
    Part **part = (Part **)(intptr_t)partPtr;
    const char *name = jstring_to_cstr(env, distName);

    uint64_t *quantities = NULL;
    uintptr_t len = part_dist_get_pb_quantities(part, name, &quantities);

    release_cstr(env, distName, name);

    if (quantities == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)len);
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        buf[i] = (jlong)quantities[i];
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    free_u64_vec(quantities, len);

    return result;
}

JNIEXPORT jdouble JNICALL
Java_com_slanttech_warecache_data_WcNative_partDistGetPb(
    JNIEnv *env, jobject thiz, jlong partPtr, jstring distName, jlong quantity
) {
    Part **part = (Part **)(intptr_t)partPtr;
    const char *name = jstring_to_cstr(env, distName);
    double price = part_dist_get_pb(part, name, (uint64_t)quantity);
    release_cstr(env, distName, name);
    return (jdouble)price;
}

JNIEXPORT jobjectArray JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetInfoKeys(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;

    char **keys = NULL;
    uintptr_t len = part_get_info_keys(part, &keys);

    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    if (keys == NULL || len == 0) {
        return (*env)->NewObjectArray(env, 0, stringClass, NULL);
    }

    jobjectArray result = (*env)->NewObjectArray(env, (jsize)len, stringClass, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        if (keys[i] != NULL) {
            jstring s = (*env)->NewStringUTF(env, keys[i]);
            (*env)->SetObjectArrayElement(env, result, (jsize)i, s);
            (*env)->DeleteLocalRef(env, s);
        }
    }

    free_string_vec(keys, len);

    return result;
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_partGetInfoVal(
    JNIEnv *env, jobject thiz, jlong partPtr, jstring key
) {
    Part **part = (Part **)(intptr_t)partPtr;
    const char *k = jstring_to_cstr(env, key);
    char **val = part_get_info_val(part, k);
    release_cstr(env, key, k);
    return char_ptr_ptr_to_jstring(env, val);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freePart(
    JNIEnv *env, jobject thiz, jlong partPtr
) {
    Part **part = (Part **)(intptr_t)partPtr;
    return (jboolean)free_part(part);
}

/* ── Sensors ─────────────────────────────────────────────── */

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cachePartGetAllSensor(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring ptype, jlong ipn
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *pt = jstring_to_cstr(env, ptype);

    /* strdup: Rust's cache_part_get_all_sensor takes ownership of ptype
       via cchar_to_string/CString::from_raw */
    Sensor ***sensors = NULL;
    uintptr_t len = cache_part_get_all_sensor(cache, strdup(pt), (uint64_t)ipn, &sensors);

    release_cstr(env, ptype, pt);

    if (sensors == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)len);
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        buf[i] = (jlong)(intptr_t)sensors[i];
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    /* Free outer array only; individual Sensor** freed via freeSensor() */
    free(sensors);

    return result;
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetSerial(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    char **serial = sensor_get_serial(sensor);
    return char_ptr_ptr_to_jstring(env, serial);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetQuantity(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    return (jlong)sensor_get_quantity(sensor);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetSensorType(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    char **st = sensor_get_sensor_type(sensor);
    return char_ptr_ptr_to_jstring(env, st);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetPartType(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    char **pt = sensor_get_part_type(sensor);
    return char_ptr_ptr_to_jstring(env, pt);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetPartIpn(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    return (jlong)sensor_get_part_ipn(sensor);
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_sensorGetLastUpdated(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    return (jlong)sensor_get_last_updated(sensor);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freeSensor(
    JNIEnv *env, jobject thiz, jlong sensorPtr
) {
    Sensor **sensor = (Sensor **)(intptr_t)sensorPtr;
    return (jboolean)free_sensor(sensor);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freeSensorVec(
    JNIEnv *env, jobject thiz, jlong basePtr, jlong len
) {
    Sensor **sensors = (Sensor **)(intptr_t)basePtr;
    return (jboolean)free_sensor_vec(sensors, (uintptr_t)len);
}

/* ── Containers ──────────────────────────────────────────── */

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetAllContainers(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;

    /* cache_get_all_containers uses vec_to_dptr: returns Container** where each
       containers[i] is Container* (individually boxed). Getters expect Container**,
       so we pass containers+i. Layout: [basePtr, &[0], &[1], ...]. Caller must
       use freeContainerVec(basePtr, count) to free. */
    Container **containers = NULL;
    uintptr_t len = cache_get_all_containers(cache, &containers);

    if (containers == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)(len + 1));
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    buf[0] = (jlong)(intptr_t)containers;
    for (uintptr_t i = 0; i < len; i++) {
        buf[i + 1] = (jlong)(intptr_t)(containers + i);
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    return result;
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetIpn(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    return (jlong)container_get_ipn(container);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetSerial(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    char *sn = NULL;
    uintptr_t len = container_get_serial(container, &sn);
    if (sn == NULL || len == 0) {
        return (*env)->NewStringUTF(env, "");
    }
    jstring result = (*env)->NewStringUTF(env, sn);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetLocation(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    char **loc = container_get_location(container);
    return char_ptr_ptr_to_jstring(env, loc);
}

JNIEXPORT jstring JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetContainerType(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    char **ct = container_get_container_type(container);
    return char_ptr_ptr_to_jstring(env, ct);
}

JNIEXPORT jint JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetDimensionX(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    return (jint)container_get_dimension_x(container);
}

JNIEXPORT jint JNICALL
Java_com_slanttech_warecache_data_WcNative_containerGetDimensionY(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    return (jint)container_get_dimension_y(container);
}

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheContainerGetAllSensors(
    JNIEnv *env, jobject thiz, jlong cachePtr, jlong containerIpn
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;

    /* cache_container_get_all_sensors uses vec_to_dptr: returns Sensor** where
       each sensors[i] is Sensor* (individually boxed). Getters expect Sensor**,
       so we pass sensors+i. Layout: [basePtr, &[0], &[1], ...]. Caller must
       use freeSensorVec(basePtr, count) to free. */
    Sensor **sensors = NULL;
    uintptr_t len = cache_container_get_all_sensors(cache, (uint64_t)containerIpn, &sensors);

    if (sensors == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)(len + 1));
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    buf[0] = (jlong)(intptr_t)sensors;
    for (uintptr_t i = 0; i < len; i++) {
        buf[i + 1] = (jlong)(intptr_t)(sensors + i);
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freeContainer(
    JNIEnv *env, jobject thiz, jlong containerPtr
) {
    Container **container = (Container **)(intptr_t)containerPtr;
    return (jboolean)free_container(container);
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_freeContainerVec(
    JNIEnv *env, jobject thiz, jlong basePtr, jlong len
) {
    Container **containers = (Container **)(intptr_t)basePtr;
    return (jboolean)free_container_vec(containers, (uintptr_t)len);
}

/* ── Sensor operations ───────────────────────────────────── */

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSensorRegisterPart(
    JNIEnv *env, jobject thiz, jlong cachePtr,
    jstring serial, jstring partType, jlong partIpn, jlong quantity
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *sn = jstring_to_cstr(env, serial);
    const char *pt = jstring_to_cstr(env, partType);

    /* strdup: Rust takes ownership of sn via CString::from_raw.
       ptype is const but Rust may still consume it internally. */
    jboolean result = (jboolean)cache_sensor_register_part(
        cache, strdup(sn), pt, (uint64_t)partIpn, (uint64_t)quantity
    );

    release_cstr(env, serial, sn);
    release_cstr(env, partType, pt);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSensorUnregisterPart(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring serial
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *sn = jstring_to_cstr(env, serial);

    /* strdup: Rust takes ownership of sn via CString::from_raw */
    jboolean result = (jboolean)cache_sensor_unregister_part(cache, strdup(sn));

    release_cstr(env, serial, sn);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheSensorReset(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring serial
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *sn = jstring_to_cstr(env, serial);

    /* strdup: Rust takes ownership of sn via CString::from_raw */
    jboolean result = (jboolean)cache_sensor_reset(cache, strdup(sn));

    release_cstr(env, serial, sn);
    return result;
}

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetAllSensors(
    JNIEnv *env, jobject thiz, jlong cachePtr
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;

    /* cache_get_all_sensors uses vec_to_dptr: returns Sensor** where each
       sensors[i] is Sensor* (individually boxed). Getters expect Sensor**,
       so we pass sensors+i. Layout: [basePtr, &[0], &[1], ...]. Caller must
       use freeSensorVec(basePtr, count) to free. */
    Sensor **sensors = NULL;
    uintptr_t len = cache_get_all_sensors(cache, &sensors);

    if (sensors == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)(len + 1));
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    buf[0] = (jlong)(intptr_t)sensors;
    for (uintptr_t i = 0; i < len; i++) {
        buf[i + 1] = (jlong)(intptr_t)(sensors + i);
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    return result;
}

JNIEXPORT jlongArray JNICALL
Java_com_slanttech_warecache_data_WcNative_cachePtypeGetAllParts(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring partType
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *pt = jstring_to_cstr(env, partType);

    /* strdup: Rust takes ownership of ptype via cchar_to_string/CString::from_raw */
    Part ***parts = NULL;
    uintptr_t len = cache_ptype_get_all_parts(cache, strdup(pt), &parts);

    release_cstr(env, partType, pt);

    if (parts == NULL || len == 0) {
        return (*env)->NewLongArray(env, 0);
    }

    jlongArray result = (*env)->NewLongArray(env, (jsize)len);
    jlong *buf = (*env)->GetLongArrayElements(env, result, NULL);
    for (uintptr_t i = 0; i < len; i++) {
        buf[i] = (jlong)(intptr_t)parts[i];
    }
    (*env)->ReleaseLongArrayElements(env, result, buf, 0);

    /* Free outer array only; individual Part*** freed via freePart() */
    free(parts);

    return result;
}

JNIEXPORT jlong JNICALL
Java_com_slanttech_warecache_data_WcNative_cacheGetPartAllSensorQuantity(
    JNIEnv *env, jobject thiz, jlong cachePtr, jstring partType, jlong ipn
) {
    DataCache **cache = (DataCache **)(intptr_t)cachePtr;
    const char *pt = jstring_to_cstr(env, partType);

    uint64_t quantity = 0;
    cache_get_part_all_sensor_quantity(cache, pt, (uint64_t)ipn, &quantity);

    release_cstr(env, partType, pt);
    return (jlong)quantity;
}
