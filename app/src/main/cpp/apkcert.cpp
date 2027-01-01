#include "apkcert.h"

#include <errno.h>
#include <fcntl.h>
#include <string.h>
#include <sys/syscall.h>
#include <unistd.h>

#include "sha256.h"

// Berkas APK dibaca langsung, bukan lewat PackageManager yang mudah dipalsukan di APK modifikasi.
namespace {
constexpr uint32_t kSchemeV2 = 0x7109871a;
constexpr uint32_t kSchemeV3 = 0xf05368c0;
constexpr int kMaxComment = 65535;
constexpr uint32_t kMaxCert = 64 * 1024;

uint32_t le32(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) | (static_cast<uint32_t>(p[3]) << 24);
}

uint64_t le64(const uint8_t* p) {
    return static_cast<uint64_t>(le32(p)) | (static_cast<uint64_t>(le32(p + 4)) << 32);
}

bool readAt(int fd, int64_t offset, void* out, size_t len) {
    if (offset < 0) return false;
    auto* p = static_cast<uint8_t*>(out);
    while (len > 0) {
        const ssize_t n = pread64(fd, p, len, offset);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return false;
        p += n;
        offset += n;
        len -= static_cast<size_t>(n);
    }
    return true;
}

// Baca panjang u32 di [pos], pastikan isinya muat sebelum [end], lalu majukan pos ke isinya.
bool enter(int fd, int64_t& pos, int64_t& end) {
    uint8_t raw[4];
    if (end - pos < 4 || !readAt(fd, pos, raw, sizeof(raw))) return false;
    pos += 4;
    const int64_t size = le32(raw);
    if (size > end - pos) return false;
    end = pos + size;
    return true;
}

int64_t findCentralDirectory(int fd) {
    const int64_t size = lseek64(fd, 0, SEEK_END);
    uint8_t tail[22];
    for (int comment = 0; comment <= kMaxComment; comment++) {
        const int64_t at = size - 22 - comment;
        if (at < 0 || !readAt(fd, at, tail, sizeof(tail))) return -1;
        if (le32(tail) == 0x06054b50 && (tail[20] | (tail[21] << 8)) == comment) return le32(tail + 16);
    }
    return -1;
}

bool digestFirstCert(int fd, int64_t pos, int64_t end, uint8_t out[32]) {
    if (!enter(fd, pos, end)) return false;  // daftar signer
    if (!enter(fd, pos, end)) return false;  // signer pertama
    if (!enter(fd, pos, end)) return false;  // signed data
    int64_t digestsEnd = end;
    if (!enter(fd, pos, digestsEnd)) return false;
    pos = digestsEnd;
    if (!enter(fd, pos, end)) return false;  // daftar sertifikat
    if (!enter(fd, pos, end)) return false;  // sertifikat pertama
    if (end == pos || end - pos > kMaxCert) return false;

    aetherx::crypto::Sha256 ctx;
    aetherx::crypto::sha256Init(ctx);
    uint8_t buf[512];
    while (pos < end) {
        const size_t n = end - pos < static_cast<int64_t>(sizeof(buf)) ? static_cast<size_t>(end - pos) : sizeof(buf);
        if (!readAt(fd, pos, buf, n)) return false;
        aetherx::crypto::sha256Update(ctx, buf, n);
        pos += static_cast<int64_t>(n);
    }
    aetherx::crypto::sha256Final(ctx, out);
    return true;
}

bool readFrom(int fd, uint8_t out[32]) {
    const int64_t directory = findCentralDirectory(fd);
    uint8_t footer[24];
    if (directory < 32 || !readAt(fd, directory - 24, footer, sizeof(footer))) return false;
    if (memcmp(footer + 8, "APK Sig Block 42", 16) != 0) return false;
    const uint64_t blockSize = le64(footer);
    if (blockSize < 24 || blockSize > static_cast<uint64_t>(directory - 8)) return false;

    int64_t pos = directory - static_cast<int64_t>(blockSize);
    const int64_t end = directory - 24;
    while (end - pos >= 12) {
        uint8_t head[12];
        if (!readAt(fd, pos, head, sizeof(head))) return false;
        const uint64_t size = le64(head);
        if (size < 4 || size > static_cast<uint64_t>(end - pos - 8)) return false;
        const uint32_t id = le32(head + 8);
        const int64_t next = pos + 8 + static_cast<int64_t>(size);
        if (id == kSchemeV2 || id == kSchemeV3) return digestFirstCert(fd, pos + 12, next, out);
        pos = next;
    }
    return false;
}
}

namespace aetherx::apkcert {
bool readCertDigest(const char* apkPath, uint8_t out[32]) {
    // syscall langsung: pengalihan berkas pada APK modifikasi biasanya hanya menyadap open() libc.
    const int fd = static_cast<int>(syscall(__NR_openat, AT_FDCWD, apkPath, O_RDONLY | O_CLOEXEC | O_LARGEFILE, 0));
    if (fd < 0) return false;
    const bool ok = readFrom(fd, out);
    close(fd);
    return ok;
}
}
