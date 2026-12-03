package com.postpole.dartlane.engine

const val DEADLOCK = "v1;4x4;1,1,0,R,2|2,3,1,D,2|3,2,3,L,2|4,0,2,U,2"
const val CHAIN = "v1;4x4;1,1,0,R,2|2,3,1,D,2|3,2,3,L,2|4,1,2,U,1"

fun board(code: String): Board =
    (BoardCode.decode(code) as DecodeResult.Ok).board
