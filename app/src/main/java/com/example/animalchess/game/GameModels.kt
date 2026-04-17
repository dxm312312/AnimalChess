package com.example.animalchess.game

enum class Player {
    RED,
    BLUE;

    fun opponent(): Player = if (this == RED) BLUE else RED
}

enum class PieceType(val rank: Int, val label: String) {
    RAT(1, "鼠"),
    CAT(2, "猫"),
    DOG(3, "狗"),
    WOLF(4, "狼"),
    LEOPARD(5, "豹"),
    TIGER(6, "虎"),
    LION(7, "狮"),
    ELEPHANT(8, "象")
}

data class Piece(
    val owner: Player,
    val type: PieceType
)

data class Position(
    val row: Int,
    val col: Int
) {
    fun isInsideBoard(): Boolean = row in 0 until BOARD_ROWS && col in 0 until BOARD_COLS
}

data class Move(val from: Position, val to: Position)

enum class CellType {
    LAND,
    RIVER,
    RED_TRAP,
    BLUE_TRAP,
    RED_DEN,
    BLUE_DEN
}

enum class MoveError {
    NO_PIECE,
    NOT_YOUR_TURN,
    NOT_ADJACENT,
    INVALID_TERRAIN,
    BLOCKED_JUMP,
    TARGET_OCCUPIED_BY_SELF,
    CANNOT_CAPTURE
}

sealed class MoveResult {
    data class Success(
        val nextState: GameState,
        val captured: Piece? = null,
        val winner: Player? = null
    ) : MoveResult()

    data class Failure(val error: MoveError) : MoveResult()
}

enum class GameDifficulty {
    CHILD,
    TEEN,
    ADULT
}

data class GameState(
    val board: Map<Position, Piece>,
    val currentPlayer: Player,
    val winner: Player? = null,
    val lastMove: Move? = null
) {
    companion object {
        fun initial(): GameState {
            val pieces = buildMap {
                put(Position(0, 0), Piece(Player.BLUE, PieceType.LION))
                put(Position(0, 6), Piece(Player.BLUE, PieceType.TIGER))
                put(Position(1, 1), Piece(Player.BLUE, PieceType.DOG))
                put(Position(1, 5), Piece(Player.BLUE, PieceType.CAT))
                put(Position(2, 0), Piece(Player.BLUE, PieceType.RAT))
                put(Position(2, 2), Piece(Player.BLUE, PieceType.LEOPARD))
                put(Position(2, 4), Piece(Player.BLUE, PieceType.WOLF))
                put(Position(2, 6), Piece(Player.BLUE, PieceType.ELEPHANT))

                put(Position(8, 6), Piece(Player.RED, PieceType.LION))
                put(Position(8, 0), Piece(Player.RED, PieceType.TIGER))
                put(Position(7, 5), Piece(Player.RED, PieceType.DOG))
                put(Position(7, 1), Piece(Player.RED, PieceType.CAT))
                put(Position(6, 6), Piece(Player.RED, PieceType.RAT))
                put(Position(6, 4), Piece(Player.RED, PieceType.LEOPARD))
                put(Position(6, 2), Piece(Player.RED, PieceType.WOLF))
                put(Position(6, 0), Piece(Player.RED, PieceType.ELEPHANT))
            }
            return GameState(board = pieces, currentPlayer = Player.RED)
        }
    }
}

const val BOARD_ROWS = 9
const val BOARD_COLS = 7

