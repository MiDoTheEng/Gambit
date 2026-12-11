package com.midotheeng.gambit.chess;

public interface Evaluator {
    Eval eval(String fen) throws java.io.IOException;
}
