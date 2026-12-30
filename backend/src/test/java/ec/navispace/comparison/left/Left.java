package ec.navispace.comparison.left;

import ec.navispace.comparison.right.Right;

/** Deliberately invalid dependency in test bytecode only. */
public record Left(Right forbidden) {}
