cmake_minimum_required(VERSION 3.22.1)
project("egaroucid_jni")

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(CROSS_COMPILE ON CACHE BOOL "Cross compile for Android" FORCE)
set(HAS_ARM_PROCESSOR ON CACHE BOOL "ARM64 processor" FORCE)
set(HAS_NO_AVX2 ON CACHE BOOL "Generic non-AVX2 build" FORCE)
set(BUILD_ENGINE_LIB ON CACHE BOOL "Build Egaroucid C API library" FORCE)
set(BUILD_CONSOLE OFF CACHE BOOL "Disable console executable" FORCE)
set(BUILD_GUI OFF CACHE BOOL "Disable desktop GUI" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build static Egaroucid library" FORCE)

set(EGAROUCID_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../../external/Egaroucid")
add_subdirectory("${EGAROUCID_ROOT}" "${CMAKE_CURRENT_BINARY_DIR}/egaroucid_build")

add_library(egaroucid_jni SHARED
    native-lib.cpp
)

target_include_directories(egaroucid_jni PRIVATE
    "${EGAROUCID_ROOT}/include"
)

target_compile_options(egaroucid_jni PRIVATE
    -O3
    -DNDEBUG
    -fexceptions
)

find_library(log-lib log)

target_link_libraries(egaroucid_jni
    egaroucid
    ${log-lib}
)
