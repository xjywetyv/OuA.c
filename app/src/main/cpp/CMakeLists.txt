cmake_minimum_required(VERSION 3.22.1)

project("OuAC")

# 本地风险规则引擎 SO
add_library(
        ouac-risk
        SHARED
        risk_engine.cpp
)
