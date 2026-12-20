#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <openssl/crypto.h>
#include "btcF_wallet.h"
#include "btcF_post_quantum.h"
#include <openssl/evp.h>
#include <openssl/x509.h>

static char *copy_passphrase(JNIEnv *env, jbyteArray bytes, size_t *length) {
    jsize n;
    char *buffer;
    if (bytes == NULL || length == NULL) return NULL;
    n = (*env)->GetArrayLength(env, bytes);
    if (n < (jsize)BTCF_WALLET_PASSPHRASE_MIN_SIZE || n > 4096) return NULL;
    buffer = OPENSSL_malloc((size_t)n + 1u);
    if (buffer == NULL) return NULL;
    (*env)->GetByteArrayRegion(env, bytes, 0, n, (jbyte *)buffer);
    if ((*env)->ExceptionCheck(env)) {
        OPENSSL_clear_free(buffer, (size_t)n + 1u);
        return NULL;
    }
    buffer[n] = '\0';
    *length = (size_t)n;
    return buffer;
}

static const char *get_path(JNIEnv *env, jstring path, const char **utf) {
    if (path == NULL || utf == NULL) return NULL;
    *utf = (*env)->GetStringUTFChars(env, path, NULL);
    return *utf;
}

JNIEXPORT jstring JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeCreateWallet(
    JNIEnv *env, jobject self, jstring path, jbyteArray passphrase, jint version) {
    const char *path_utf = NULL;
    char *pass = NULL;
    size_t pass_size = 0u;
    char address[BTCF_ADDRESS_BUFFER_SIZE] = {0};
    jstring result = NULL;
    (void)self;
    if (version < 0 || version > 255 || get_path(env, path, &path_utf) == NULL) return NULL;
    pass = copy_passphrase(env, passphrase, &pass_size);
    if (pass != NULL &&
        btcF_wallet_create_file(path_utf, pass, pass_size, (uint8_t)version,
                                address, sizeof(address))) {
        result = (*env)->NewStringUTF(env, address);
    }
    OPENSSL_cleanse(address, sizeof(address));
    if (pass != NULL) OPENSSL_clear_free(pass, pass_size + 1u);
    (*env)->ReleaseStringUTFChars(env, path, path_utf);
    return result;
}

JNIEXPORT jstring JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeGetAddress(
    JNIEnv *env, jobject self, jstring path, jbyteArray passphrase, jint version) {
    const char *path_utf = NULL;
    char *pass = NULL;
    size_t pass_size = 0u;
    char address[BTCF_ADDRESS_BUFFER_SIZE] = {0};
    jstring result = NULL;
    (void)self;
    if (version < 0 || version > 255 || get_path(env, path, &path_utf) == NULL) return NULL;
    pass = copy_passphrase(env, passphrase, &pass_size);
    if (pass != NULL &&
        btcF_wallet_get_address_file(path_utf, pass, pass_size, (uint8_t)version,
                                     address, sizeof(address))) {
        result = (*env)->NewStringUTF(env, address);
    }
    OPENSSL_cleanse(address, sizeof(address));
    if (pass != NULL) OPENSSL_clear_free(pass, pass_size + 1u);
    (*env)->ReleaseStringUTFChars(env, path, path_utf);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeChangePassphrase(
    JNIEnv *env, jobject self, jstring path, jbyteArray old_passphrase,
    jbyteArray new_passphrase) {
    const char *path_utf = NULL;
    char *old_pass = NULL, *new_pass = NULL;
    size_t old_size = 0u, new_size = 0u;
    jboolean result = JNI_FALSE;
    (void)self;
    if (get_path(env, path, &path_utf) == NULL) return JNI_FALSE;
    old_pass = copy_passphrase(env, old_passphrase, &old_size);
    new_pass = copy_passphrase(env, new_passphrase, &new_size);
    if (old_pass != NULL && new_pass != NULL &&
        btcF_wallet_change_passphrase_file(path_utf, old_pass, old_size,
                                           new_pass, new_size)) result = JNI_TRUE;
    if (old_pass != NULL) OPENSSL_clear_free(old_pass, old_size + 1u);
    if (new_pass != NULL) OPENSSL_clear_free(new_pass, new_size + 1u);
    (*env)->ReleaseStringUTFChars(env, path, path_utf);
    return result;
}

JNIEXPORT jstring JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeImportWif(
    JNIEnv *env, jobject self, jstring wif, jstring path,
    jbyteArray passphrase, jint wif_version, jint address_version) {
    const char *wif_utf = NULL, *path_utf = NULL;
    char *pass = NULL;
    size_t pass_size = 0u;
    char address[BTCF_ADDRESS_BUFFER_SIZE] = {0};
    jstring result = NULL;
    (void)self;
    if (wif_version < 0 || wif_version > 255 ||
        address_version < 0 || address_version > 255 ||
        wif == NULL || path == NULL) return NULL;
    wif_utf = (*env)->GetStringUTFChars(env, wif, NULL);
    path_utf = (*env)->GetStringUTFChars(env, path, NULL);
    if (wif_utf == NULL || path_utf == NULL) goto done;
    pass = copy_passphrase(env, passphrase, &pass_size);
    if (pass != NULL &&
        btcF_wallet_import_wif_file(wif_utf, (uint8_t)wif_version,
            path_utf, pass, pass_size, (uint8_t)address_version,
            address, sizeof(address))) result = (*env)->NewStringUTF(env, address);
done:
    OPENSSL_cleanse(address, sizeof(address));
    if (pass != NULL) OPENSSL_clear_free(pass, pass_size + 1u);
    if (wif_utf != NULL) (*env)->ReleaseStringUTFChars(env, wif, wif_utf);
    if (path_utf != NULL) (*env)->ReleaseStringUTFChars(env, path, path_utf);
    return result;
}

JNIEXPORT jstring JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeExportWif(
    JNIEnv *env, jobject self, jstring path, jbyteArray passphrase, jint version) {
    const char *path_utf = NULL;
    char *pass = NULL;
    size_t pass_size = 0u;
    char wif[BTCF_WIF_BUFFER_SIZE] = {0};
    jstring result = NULL;
    (void)self;
    if (version < 0 || version > 255 || get_path(env, path, &path_utf) == NULL) return NULL;
    pass = copy_passphrase(env, passphrase, &pass_size);
    if (pass != NULL &&
        btcF_wallet_export_wif_file(path_utf, pass, pass_size, (uint8_t)version,
                                    wif, sizeof(wif))) result = (*env)->NewStringUTF(env, wif);
    OPENSSL_cleanse(wif, sizeof(wif));
    if (pass != NULL) OPENSSL_clear_free(pass, pass_size + 1u);
    (*env)->ReleaseStringUTFChars(env, path, path_utf);
    return result;
}

JNIEXPORT jobjectArray JNICALL
Java_org_bitcoinfaucet_wallet_ParticipationService_nativeGenerateDeviceIdentity(
    JNIEnv *env, jobject self) {
    uint8_t private_der[BTCF_PQ_PRIVATE_KEY_DER_MAX];
    uint8_t public_der[BTCF_PQ_PUBLIC_KEY_DER_MAX];
    uint8_t public_raw[1952];
    size_t private_size = 0u, public_size = 0u, raw_size = sizeof(public_raw);
    const unsigned char *cursor;
    EVP_PKEY *key = NULL;
    jclass byte_array_class;
    jobjectArray result = NULL;
    jbyteArray private_array = NULL, public_array = NULL;
    (void)self;
    memset(private_der, 0, sizeof(private_der));
    memset(public_der, 0, sizeof(public_der));
    memset(public_raw, 0, sizeof(public_raw));

    if (!btcF_pq_ml_dsa_65_available() ||
        !btcF_pq_ml_dsa_65_generate(
            private_der, sizeof(private_der), &private_size,
            public_der, sizeof(public_der), &public_size)) goto done;

    cursor = public_der;
    key = d2i_PUBKEY(NULL, &cursor, (long)public_size);
    if (key == NULL || cursor != public_der + public_size ||
        EVP_PKEY_get_raw_public_key(key, public_raw, &raw_size) != 1 ||
        raw_size != sizeof(public_raw)) goto done;

    byte_array_class = (*env)->FindClass(env, "[B");
    if (byte_array_class == NULL) goto done;
    result = (*env)->NewObjectArray(env, 2, byte_array_class, NULL);
    if (result == NULL) goto done;
    private_array = (*env)->NewByteArray(env, (jsize)private_size);
    public_array = (*env)->NewByteArray(env, (jsize)raw_size);
    if (private_array == NULL || public_array == NULL) {
        result = NULL;
        goto done;
    }
    (*env)->SetByteArrayRegion(env, private_array, 0, (jsize)private_size,
                               (const jbyte *)private_der);
    (*env)->SetByteArrayRegion(env, public_array, 0, (jsize)raw_size,
                               (const jbyte *)public_raw);
    if ((*env)->ExceptionCheck(env)) {
        result = NULL;
        goto done;
    }
    (*env)->SetObjectArrayElement(env, result, 0, private_array);
    (*env)->SetObjectArrayElement(env, result, 1, public_array);
    if ((*env)->ExceptionCheck(env)) result = NULL;

done:
    if (private_array != NULL) (*env)->DeleteLocalRef(env, private_array);
    if (public_array != NULL) (*env)->DeleteLocalRef(env, public_array);
    EVP_PKEY_free(key);
    OPENSSL_cleanse(private_der, sizeof(private_der));
    OPENSSL_cleanse(public_der, sizeof(public_der));
    OPENSSL_cleanse(public_raw, sizeof(public_raw));
    return result;
}

JNIEXPORT jbyteArray JNICALL
Java_org_bitcoinfaucet_wallet_ParticipationService_nativeSignDeviceIdentity(
    JNIEnv *env, jobject self, jbyteArray private_key_der, jbyteArray message) {
    jsize private_size = 0, message_size = 0;
    uint8_t *private_copy = NULL, *message_copy = NULL;
    uint8_t signature[BTCF_PQ_SIGNATURE_MAX];
    size_t signature_size = 0u;
    jbyteArray result = NULL;
    (void)self;
    memset(signature, 0, sizeof(signature));
    if (private_key_der == NULL || message == NULL) goto done;
    private_size = (*env)->GetArrayLength(env, private_key_der);
    message_size = (*env)->GetArrayLength(env, message);
    if (private_size <= 0 || private_size > (jsize)BTCF_PQ_PRIVATE_KEY_DER_MAX ||
        message_size <= 0 || message_size > 65536) goto done;
    private_copy = OPENSSL_malloc((size_t)private_size);
    message_copy = OPENSSL_malloc((size_t)message_size);
    if (private_copy == NULL || message_copy == NULL) goto done;
    (*env)->GetByteArrayRegion(env, private_key_der, 0, private_size,
                               (jbyte *)private_copy);
    (*env)->GetByteArrayRegion(env, message, 0, message_size,
                               (jbyte *)message_copy);
    if ((*env)->ExceptionCheck(env) ||
        !btcF_pq_ml_dsa_65_sign(
            private_copy, (size_t)private_size,
            message_copy, (size_t)message_size,
            signature, sizeof(signature), &signature_size) ||
        signature_size != 3309u) goto done;
    result = (*env)->NewByteArray(env, (jsize)signature_size);
    if (result != NULL)
        (*env)->SetByteArrayRegion(env, result, 0, (jsize)signature_size,
                                   (const jbyte *)signature);
    if ((*env)->ExceptionCheck(env)) result = NULL;

done:
    if (private_copy != NULL)
        OPENSSL_clear_free(private_copy, (size_t)private_size);
    if (message_copy != NULL)
        OPENSSL_clear_free(message_copy, (size_t)message_size);
    OPENSSL_cleanse(signature, sizeof(signature));
    return result;
}

JNIEXPORT jbyteArray JNICALL
Java_org_bitcoinfaucet_wallet_MainActivity_nativeWalletPublicKey(
    JNIEnv *env, jobject self, jbyteArray encoded) {
    unsigned char der[BTCF_PQ_PRIVATE_KEY_DER_MAX];
    unsigned char raw[1952];
    const unsigned char *cursor = der;
    size_t raw_size = sizeof(raw);
    EVP_PKEY *key = NULL;
    jbyteArray result = NULL;
    jsize n;
    (void)self;
    if (encoded == NULL) return NULL;
    n = (*env)->GetArrayLength(env, encoded);
    if (n <= 0 || (size_t)n > sizeof(der)) return NULL;
    (*env)->GetByteArrayRegion(env, encoded, 0, n, (jbyte *)der);
    if ((*env)->ExceptionCheck(env)) goto done;
    key = d2i_AutoPrivateKey(NULL, &cursor, (long)n);
    if (key == NULL || cursor != der + n ||
        !EVP_PKEY_is_a(key, "ML-DSA-65") ||
        EVP_PKEY_get_raw_public_key(key, raw, &raw_size) != 1 ||
        raw_size != sizeof(raw)) goto done;
    result = (*env)->NewByteArray(env, (jsize)raw_size);
    if (result != NULL)
        (*env)->SetByteArrayRegion(env, result, 0, (jsize)raw_size, (const jbyte *)raw);
done:
    EVP_PKEY_free(key);
    OPENSSL_cleanse(der, sizeof(der));
    OPENSSL_cleanse(raw, sizeof(raw));
    return result;
}
