cmake_minimum_required(VERSION 3.22)
project(aiden_omni)
add_library(aiden_omni SHARED omni_jni.cpp)
# TODO(stage2): add llama.cpp submodule, link llama + mtmd:
# add_subdirectory(../../../../external/llama.cpp llama)
# target_link_libraries(aiden_omni llama mtmd log)
find_library(log-lib log)
target_link_libraries(aiden_omni ${log-lib})
