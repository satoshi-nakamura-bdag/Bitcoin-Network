cmake_minimum_required(VERSION 3.22.1)
project(btcF_android_wallet C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS OFF)

if(NOT DEFINED OPENSSL_ROOT_DIR)
    message(FATAL_ERROR "OPENSSL_ROOT_DIR must point to the Android OpenSSL installation.")
endif()

if(NOT EXISTS "${OPENSSL_ROOT_DIR}/include/openssl/evp.h" OR
   NOT EXISTS "${OPENSSL_ROOT_DIR}/lib/libcrypto.a")
    message(FATAL_ERROR "Android OpenSSL headers or libcrypto.a were not found.")
endif()

add_library(crypto STATIC IMPORTED)
set_target_properties(crypto PROPERTIES
    IMPORTED_LOCATION "${OPENSSL_ROOT_DIR}/lib/libcrypto.a"
    INTERFACE_INCLUDE_DIRECTORIES "${OPENSSL_ROOT_DIR}/include"
)

set(BTCF_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../../")
add_library(btcF_wallet SHARED
    native_wallet.c
    "${BTCF_ROOT}/src/crypto.c"
    "${BTCF_ROOT}/src/post_quantum.c"
    "${BTCF_ROOT}/src/wallet_keys.c"
    "${BTCF_ROOT}/src/wallet.c"
)
target_include_directories(btcF_wallet PRIVATE "${BTCF_ROOT}/include")
target_link_libraries(btcF_wallet PRIVATE crypto log dl)
target_compile_options(btcF_wallet PRIVATE -Wall -Wextra -Wpedantic -Werror)
target_link_options(btcF_wallet PRIVATE "-Wl,-z,max-page-size=16384")
