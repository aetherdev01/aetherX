#pragma once

#include <stdint.h>

namespace aetherx::apkcert {
// SHA-256 sertifikat penanda tangan pertama dari APK Signing Block (skema v2, atau v3).
bool readCertDigest(const char* apkPath, uint8_t out[32]);
}
