package com.example.animalchess.game

object BoardTerrain {
    private val riverCells = buildSet {
        for (row in 3..5) {
            add(Position(row, 1))
            add(Position(row, 2))
            add(Position(row, 4))
            add(Position(row, 5))
        }
    }

    private val redTraps = setOf(Position(8, 2), Position(8, 4), Position(7, 3))
    private val blueTraps = setOf(Position(0, 2), Position(0, 4), Position(1, 3))
    val redDen = Position(8, 3)
    val blueDen = Position(0, 3)

    fun cellTypeAt(position: Position): CellType = when {
        position == redDen -> CellType.RED_DEN
        position == blueDen -> CellType.BLUE_DEN
        position in redTraps -> CellType.RED_TRAP
        position in blueTraps -> CellType.BLUE_TRAP
        position in riverCells -> CellType.RIVER
        else -> CellType.LAND
    }

    fun isRiver(position: Position): Boolean = position in riverCells
    fun isOwnDen(player: Player, position: Position): Boolean {
        return (player == Player.RED && position == redDen) || (player == Player.BLUE && position == blueDen)
    }

    fun isEnemyDen(player: Player, position: Position): Boolean {
        return (player == Player.RED && position == blueDen) || (player == Player.BLUE && position == redDen)
    }

    fun isEnemyTrap(defender: Piece, position: Position): Boolean {
        return (defender.owner == Player.RED && cellTypeAt(position) == CellType.BLUE_TRAP) ||
            (defender.owner == Player.BLUE && cellTypeAt(position) == CellType.RED_TRAP)
    }
}

