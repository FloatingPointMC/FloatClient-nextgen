cmake_minimum_required(VERSION 3.20)
project(float_smtc LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if (MSVC)
    set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")
endif()

add_library(float_smtc SHARED
    src/dllmain.cpp
    src/smtc_bridge.cpp
)

target_include_directories(float_smtc PUBLIC
    "${CMAKE_CURRENT_SOURCE_DIR}/include"
)

target_compile_definitions(float_smtc PRIVATE
    FLOAT_SMTC_EXPORTS
    UNICODE
    _UNICODE
)

if (MSVC)
    target_compile_options(float_smtc PRIVATE
        /EHsc
        /utf-8
        /W3
        /O2
    )
endif()

target_link_libraries(float_smtc PRIVATE
    windowsapp
)

add_executable(smtc_cli_test
    test/smtc_cli_test.cpp
)

target_include_directories(smtc_cli_test PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}/include"
)

if (MSVC)
    target_compile_options(smtc_cli_test PRIVATE
        /EHsc
        /utf-8
        /W3
    )
endif()

target_link_libraries(smtc_cli_test PRIVATE
    float_smtc
)
