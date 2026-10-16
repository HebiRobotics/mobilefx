cmake_minimum_required(VERSION 3.22.1)
project(mobile_stub_hostlib C)

add_library(mobile_stub_hostlib SHARED mobile_stub_hostlib.c)
target_link_libraries(mobile_stub_hostlib log)
