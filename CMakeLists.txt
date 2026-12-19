cmake_minimum_required(VERSION 3.20)
project(bitcoin_faucet VERSION 0.1.0 LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS OFF)

find_package(OpenSSL REQUIRED COMPONENTS Crypto)

add_library(btcF_core
    src/supply.c
    src/device.c
    src/device_entitlement.c
    src/amount.c
    src/btcn_address.c
    src/block.c
    src/merkle.c
    src/crypto.c
    src/post_quantum.c
    src/transaction.c
    src/utxo.c
    src/wallet_keys.c
    src/wallet_hybrid.c
    src/wallet.c
    src/p2p.c
    src/p2p_handshake.c
    src/p2p_inventory.c
    src/p2p_messages.c
    src/p2p_headers.c
    src/p2p_requests.c
    src/p2p_peers.c
    src/p2p_session.c
    src/eligibility.c
    src/proposer.c
    src/bft.c
    src/bft_hybrid.c
    src/pof_participation.c
)
target_include_directories(btcF_core PUBLIC include)
target_link_libraries(btcF_core PUBLIC OpenSSL::Crypto)

if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_core PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()

enable_testing()

add_executable(btcF_supply_tests tests/test_supply.c)
target_link_libraries(btcF_supply_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_supply_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME supply_invariants COMMAND btcF_supply_tests)

add_executable(btcF_device_tests tests/test_device.c)
target_link_libraries(btcF_device_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_device_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME device_weight_invariants COMMAND btcF_device_tests)

add_executable(btcF_device_entitlement_tests tests/test_device_entitlement.c)
target_link_libraries(btcF_device_entitlement_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_device_entitlement_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME signed_device_entitlement COMMAND btcF_device_entitlement_tests)


add_executable(btcn_address_tests tests/test_btcn_address.c)
target_link_libraries(btcn_address_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcn_address_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME btcn_bech32m_address_invariants COMMAND btcn_address_tests)

add_executable(btcF_amount_tests tests/test_amount.c)
target_link_libraries(btcF_amount_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_amount_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME amount_invariants COMMAND btcF_amount_tests)

add_executable(btcF_block_tests tests/test_block.c)
target_link_libraries(btcF_block_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_block_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME block_header_invariants COMMAND btcF_block_tests)

add_executable(btcF_merkle_tests tests/test_merkle.c)
target_link_libraries(btcF_merkle_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_merkle_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME merkle_tree_invariants COMMAND btcF_merkle_tests)

add_executable(btcF_post_quantum_tests tests/test_post_quantum.c)
target_link_libraries(btcF_post_quantum_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_post_quantum_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME post_quantum_ml_dsa_65 COMMAND btcF_post_quantum_tests)

add_executable(btcF_crypto_tests tests/test_crypto.c)
target_link_libraries(btcF_crypto_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_crypto_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME ed25519_crypto_invariants COMMAND btcF_crypto_tests)

add_executable(btcF_utxo_tests tests/test_utxo.c)
target_link_libraries(btcF_utxo_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_utxo_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME utxo_ledger_invariants COMMAND btcF_utxo_tests)

add_executable(btcF_utxo_apply_tests tests/test_utxo_apply.c)
target_link_libraries(btcF_utxo_apply_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_utxo_apply_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME utxo_transaction_application COMMAND btcF_utxo_apply_tests)

add_executable(btcF_utxo_snapshot_tests tests/test_utxo_snapshot.c)
target_link_libraries(btcF_utxo_snapshot_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_utxo_snapshot_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME utxo_snapshot_persistence COMMAND btcF_utxo_snapshot_tests)

add_executable(btcF_transaction_tests tests/test_transaction.c)
target_link_libraries(btcF_transaction_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_transaction_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME transaction_serialization_invariants COMMAND btcF_transaction_tests)

add_executable(btcF_wallet_keys_tests tests/test_wallet_keys.c)
target_link_libraries(btcF_wallet_keys_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_wallet_keys_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME wallet_wif_invariants COMMAND btcF_wallet_keys_tests)

add_executable(btcF_wallet_hybrid_tests tests/test_wallet_hybrid.c)
target_link_libraries(btcF_wallet_hybrid_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_wallet_hybrid_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME wallet_hybrid_signature_invariants COMMAND btcF_wallet_hybrid_tests)

add_executable(btcF_p2p_tests tests/test_p2p.c)
target_link_libraries(btcF_p2p_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_frame_invariants COMMAND btcF_p2p_tests)

add_executable(btcF_p2p_handshake_tests tests/test_p2p_handshake.c)
target_link_libraries(btcF_p2p_handshake_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_handshake_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_version_handshake COMMAND btcF_p2p_handshake_tests)

add_executable(btcF_p2p_inventory_tests tests/test_p2p_inventory.c)
target_link_libraries(btcF_p2p_inventory_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_inventory_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_inventory_codec COMMAND btcF_p2p_inventory_tests)

add_executable(btcF_p2p_messages_tests tests/test_p2p_messages.c)
target_link_libraries(btcF_p2p_messages_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_messages_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_inventory_messages COMMAND btcF_p2p_messages_tests)

add_executable(btcF_p2p_headers_tests tests/test_p2p_headers.c)
target_link_libraries(btcF_p2p_headers_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_headers_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_block_header_sync COMMAND btcF_p2p_headers_tests)

add_executable(btcF_p2p_requests_tests tests/test_p2p_requests.c)
target_link_libraries(btcF_p2p_requests_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_requests_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_request_tracking COMMAND btcF_p2p_requests_tests)

add_executable(btcF_eligibility_tests tests/test_eligibility.c)
target_link_libraries(btcF_eligibility_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_eligibility_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME eligibility_replay_invariants COMMAND btcF_eligibility_tests)
 
add_executable(btcF_proposer_tests tests/test_proposer.c)
target_link_libraries(btcF_proposer_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_proposer_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME proposer_selection_invariants COMMAND btcF_proposer_tests)

add_executable(btcF_bft_tests tests/test_bft.c)
target_link_libraries(btcF_bft_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_bft_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME bft_vote_certificate_invariants COMMAND btcF_bft_tests)

add_executable(btcF_bft_hybrid_tests tests/test_bft_hybrid.c)
target_link_libraries(btcF_bft_hybrid_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_bft_hybrid_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME bft_hybrid_v2_invariants COMMAND btcF_bft_hybrid_tests)

add_executable(btcF_pof_participation_tests tests/test_pof_participation.c)
target_link_libraries(btcF_pof_participation_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_pof_participation_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME pof_participation_replay_invariants COMMAND btcF_pof_participation_tests)

add_executable(btcF_wallet_cli apps/wallet-cli/main.c)
target_link_libraries(btcF_wallet_cli PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_wallet_cli PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()

add_executable(btcF_wallet_tests tests/test_wallet.c)
target_link_libraries(btcF_wallet_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_wallet_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME wallet_file_workflow COMMAND btcF_wallet_tests)

add_executable(btcF_p2p_peers_tests tests/test_p2p_peers.c)
target_link_libraries(btcF_p2p_peers_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_peers_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_peer_registry COMMAND btcF_p2p_peers_tests)

add_executable(btcF_p2p_session_tests tests/test_p2p_session.c)
target_link_libraries(btcF_p2p_session_tests PRIVATE btcF_core)
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
    target_compile_options(btcF_p2p_session_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
add_test(NAME p2p_session_lifecycle COMMAND btcF_p2p_session_tests)

# Release and RelWithDebInfo define NDEBUG; keep assert-based test checks active.
# Apply after every test target has been declared so no test silently compiles
# its assertions away in CI.
get_property(BTCN_ALL_TARGETS DIRECTORY PROPERTY BUILDSYSTEM_TARGETS)
foreach(BTCN_TARGET IN LISTS BTCN_ALL_TARGETS)
    if(BTCN_TARGET MATCHES "_tests$")
        target_compile_options(${BTCN_TARGET} PRIVATE
            $<$<C_COMPILER_ID:GNU,Clang>:-UNDEBUG>)
    endif()
endforeach()
