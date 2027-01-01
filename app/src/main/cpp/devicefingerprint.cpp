#include <jni.h>
#include <stdint.h>
#include <string.h>

#include "native_symbols.h"
#include "common.h"
#include "devicefingerprint.h"
#include "sha256.h"

namespace {
using aetherx::devicefingerprint::kDigestLen;
using aetherx::devicefingerprint::kMaxInputLen;

constexpr int kKeyLen = 32;

constexpr uint8_t kFingerprintXorKey[kKeyLen] = {
    0xAF, 0x69, 0x79, 0x70, 0xD0, 0x49, 0xEA, 0x26, 0xCD, 0xF8, 0xF0, 0x6C,
    0xAB, 0xE4, 0x5A, 0x8B, 0x6A, 0x3E, 0x09, 0x25, 0xB3, 0xB2, 0x39, 0xFE,
    0xC4, 0xCA, 0x18, 0x3E, 0xB8, 0x6F, 0x39, 0xBC,
};

constexpr uint8_t kFingerprintEncodedKey[kKeyLen] = {
    0x91, 0xD1, 0x2A, 0xBF, 0xF4, 0xC2, 0x3E, 0x0C, 0xBA, 0x16, 0x9E, 0x70,
    0x03, 0xBF, 0x35, 0x1A, 0x27, 0xB8, 0x36, 0x40, 0xDC, 0x29, 0x1A, 0xAC,
    0x0D, 0x31, 0x29, 0xCE, 0x14, 0x30, 0x3B, 0x3B,
};

constexpr bool arraysEqual(const uint8_t* a, const uint8_t* b, int n) {
    for (int i = 0; i < n; i++) {
        if (a[i] != b[i]) return false;
    }
    return true;
}

static_assert(!arraysEqual(kFingerprintXorKey, kFingerprintEncodedKey, kKeyLen),
              "kFingerprintXorKey and kFingerprintEncodedKey are still identical placeholders — "
              "generate the real HMAC key and XOR-encode it before building release.");
}

extern "C" jbyteArray JNICALL
nfgp(JNIEnv* env, jobject, jbyteArray rawInput) {
    if (rawInput == nullptr) return nullptr;

    const jsize len = env->GetArrayLength(rawInput);
    if (len <= 0) return nullptr;

    const size_t useLen =
        (static_cast<size_t>(len) > kMaxInputLen) ? kMaxInputLen : static_cast<size_t>(len);

    uint8_t inputBuf[kMaxInputLen];
    env->GetByteArrayRegion(rawInput, 0, static_cast<jsize>(useLen),
                             reinterpret_cast<jbyte*>(inputBuf));

    uint8_t key[kKeyLen];
    aetherx::common::xorDecode(kFingerprintEncodedKey, kFingerprintXorKey, key, kKeyLen);

    uint8_t digest[kDigestLen];
    aetherx::crypto::hmacSha256(key, kKeyLen, inputBuf, useLen, digest);
    memset(key, 0, sizeof(key));

    jbyteArray result = env->NewByteArray(kDigestLen);
    if (result == nullptr) {
        memset(digest, 0, sizeof(digest));
        return nullptr;
    }
    env->SetByteArrayRegion(result, 0, kDigestLen, reinterpret_cast<jbyte*>(digest));
    memset(digest, 0, sizeof(digest));
    return result;
}
