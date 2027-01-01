#pragma once

#include <stddef.h>
#include <stdint.h>

namespace aetherx::crypto {
inline constexpr size_t kSha256Len = 32;

struct Sha256 {
    uint32_t h[8];
    uint8_t block[64];
    size_t used;
    uint64_t total;
};

void sha256Init(Sha256& ctx);
void sha256Update(Sha256& ctx, const uint8_t* data, size_t len);
void sha256Final(Sha256& ctx, uint8_t out[kSha256Len]);

void hmacSha256(const uint8_t* key, size_t keyLen, const uint8_t* msg, size_t msgLen, uint8_t out[kSha256Len]);
}
