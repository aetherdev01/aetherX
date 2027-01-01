#include <jni.h>
#include <stdint.h>
#include <string.h>

#include "apkcert.h"
#include "common.h"
#include "native_symbols.h"
#include "sha256.h"

// Sidik sertifikat rilis, diisi Gradle dari keystore yang dipakai menandatangani APK. Kosong pada
// build tanpa keystore: pemeriksaan tanda tangan dilewati supaya build lokal tetap jalan.
#ifndef AETHERX_CERT_SHA256
#define AETHERX_CERT_SHA256 ""
#endif

namespace {
constexpr int kOfficial = 1;
constexpr int kUnknown = 0;
constexpr int kModified = -1;
constexpr size_t kMaxMessage = 1024;

constexpr char kExpected[] = AETHERX_CERT_SHA256;
static_assert(sizeof(kExpected) == 1 || sizeof(kExpected) == 65, "AETHERX_CERT_SHA256 harus 64 digit hex");

constexpr uint8_t kSealKeyA[32] = {
    0x2C, 0x1C, 0xB4, 0x28, 0x04, 0x62, 0xAD, 0xDF, 0x0C, 0xD0, 0xA2, 0x54,
    0x02, 0x96, 0x08, 0x94, 0x0E, 0xF1, 0x52, 0x39, 0x80, 0xAD, 0xDB, 0x30,
    0x71, 0x0E, 0x29, 0xB7, 0x0C, 0xF3, 0xBA, 0xC5,
};
constexpr uint8_t kSealKeyB[32] = {
    0xC7, 0xCE, 0x9A, 0xEA, 0x53, 0x2A, 0x78, 0x16, 0x40, 0x30, 0x2C, 0x98,
    0xD0, 0x62, 0xD1, 0xF3, 0x0D, 0x2E, 0xAD, 0x09, 0x6B, 0xE0, 0xA6, 0x2F,
    0x5E, 0xC0, 0x6A, 0x89, 0x0E, 0x24, 0x3C, 0x34,
};

int g_state = kUnknown;
bool g_inspected = false;

int nibble(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    return -1;
}

int inspect(const char* path) {
    if (sizeof(kExpected) != 65) return kUnknown;
    uint8_t expected[32];
    for (int i = 0; i < 32; i++) {
        const int hi = nibble(kExpected[i * 2]);
        const int lo = nibble(kExpected[i * 2 + 1]);
        if (hi < 0 || lo < 0) return kUnknown;
        expected[i] = static_cast<uint8_t>((hi << 4) | lo);
    }
    uint8_t actual[32];
    // Berkas tidak terbaca bukan bukti modifikasi; jangan hukum pengguna sah.
    if (!aetherx::apkcert::readCertDigest(path, actual)) return kUnknown;
    return aetherx::common::constantTimeEquals(expected, actual, sizeof(actual)) ? kOfficial : kModified;
}
}

extern "C" jint JNICALL nlvi(JNIEnv* env, jobject, jstring apkPath) {
    if (apkPath == nullptr) return kUnknown;
    const char* path = env->GetStringUTFChars(apkPath, nullptr);
    if (path == nullptr) return kUnknown;
    g_state = inspect(path);
    g_inspected = true;
    env->ReleaseStringUTFChars(apkPath, path);
    return g_state;
}

extern "C" jbyteArray JNICALL nlvs(JNIEnv* env, jobject, jbyteArray message) {
    // Tanpa segel tidak ada status member, jadi mengubah pemeriksaan di sisi Kotlin saja tidak cukup.
    if (message == nullptr || !g_inspected || g_state == kModified) return nullptr;
    const jsize len = env->GetArrayLength(message);
    if (len <= 0 || static_cast<size_t>(len) > kMaxMessage) return nullptr;
    uint8_t buf[kMaxMessage];
    env->GetByteArrayRegion(message, 0, len, reinterpret_cast<jbyte*>(buf));

    uint8_t key[32];
    aetherx::common::xorDecode(kSealKeyA, kSealKeyB, key, sizeof(key));
    uint8_t seal[32];
    aetherx::crypto::hmacSha256(key, sizeof(key), buf, static_cast<size_t>(len), seal);
    memset(key, 0, sizeof(key));

    jbyteArray result = env->NewByteArray(sizeof(seal));
    if (result != nullptr) env->SetByteArrayRegion(result, 0, sizeof(seal), reinterpret_cast<jbyte*>(seal));
    return result;
}
