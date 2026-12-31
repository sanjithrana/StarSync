# StarSync .star archive format

Applies to Vault.java in the 0.19.0 preview. This describes standalone archives. Cloud repositories and recovery kits have separate formats.

## Encoding

The header contains four bytes 53 53 56 31 followed by a fresh 32-byte salt. Java derives a 256-bit AES key with PBKDF2WithHmacSHA256, 600,000 iterations and the supplied passphrase via PBEKeySpec. Writers require at least 12 Java characters. Keep the exact passphrase. Verify non-ASCII interoperability before using another implementation.

Each record starts with one type byte and a four-byte big-endian encrypted length. The payload includes the 16-byte GCM tag. The allowed length is 16 through 262,160 inclusive. AES/GCM/NoPadding uses a 12-byte IV containing the four magic bytes followed by a big-endian 64-bit record counter starting at zero. The single type byte is additional authenticated data. Each record increments the counter. Writers and readers stop before counter 4,294,967,295.

| Type | Plaintext |
|---|---|
| 1 | File path in UTF-8 |
| 2 | Raw file bytes up to 262,144 bytes |
| 3 | Empty end-of-file marker |
| 4 | Empty end-of-archive marker |
| 5 | Directory path in UTF-8 |
| 6 | One compressed block produced by Java Deflater with zlib framing |

Paths use forward slashes. Empty components, dot segments, backslashes, colons, NUL, trailing spaces and trailing periods are rejected. The reader checks case-insensitive duplicates. A file starts with type 1, followed by zero or more data blocks and type 3. Type 6 requires 0.16 or newer and expands to at most 262,144 bytes. A complete archive ends with type 4 and immediate EOF. The recovery target verifies written bytes against a SHA-256 digest calculated while reading.

## Review invitation

Please review reader and writer interoperability, resource bounds, error handling and recovery behavior with synthetic files. Include the build, OS, steps and expected results. Keep private files and credentials out of reports. This specification and the regression suite have not undergone independent certification.
