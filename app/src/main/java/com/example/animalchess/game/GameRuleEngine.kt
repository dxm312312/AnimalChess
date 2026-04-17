package com.example.animalchess.game

class GameRuleEngine {
    private val directions = listOf(
        Position(-1, 0),
        Position(1, 0),
        Position(0, -1),
        Position(0, 1)
    )

    fun legalMovesFor(state: GameState, from: Position): List<Move> {
        val piece = state.board[from] ?: return emptyList()
        if (piece.owner != state.currentPlayer || state.winner != null) return emptyList()
        return directions.mapNotNull { dir ->
            val basicTarget = Position(from.row + dir.row, from.col + dir.col)
            val target = if (piece.type == PieceType.LION || piece.type == PieceType.TIGER) {
                resolveJumpTarget(state, piece, dir, basicTarget)
            } else {
                basicTarget
            } ?: return@mapNotNull null

            when (validateMove(state, Move(from, target))) {
                is MoveResult.Success -> Move(from, target)
                is MoveResult.Failure -> null
            }
        }
    }

    fun validateMove(state: GameState, move: Move): MoveResult {
        val piece = state.board[move.from] ?: return MoveResult.Failure(MoveError.NO_PIECE)
        if (piece.owner != state.currentPlayer) return MoveResult.Failure(MoveError.NOT_YOUR_TURN)
        val deltaRow = move.to.row - move.from.row
        val deltaCol = move.to.col - move.from.col
        val manhattan = kotlin.math.abs(deltaRow) + kotlin.math.abs(deltaCol)
        val isOrthogonal = deltaRow == 0 || deltaCol == 0
        if (!isOrthogonal) {
            return MoveResult.Failure(MoveError.NOT_ADJACENT)
        }
        if (piece.type != PieceType.LION && piece.type != PieceType.TIGER && manhattan != 1) {
            return MoveResult.Failure(MoveError.NOT_ADJACENT)
        }

        val jumpAwareTarget = normalizeTargetForJump(state, piece, move)
            ?: return MoveResult.Failure(
                if ((piece.type == PieceType.LION || piece.type == PieceType.TIGER) && manhattan > 1) {
                    MoveError.BLOCKED_JUMP
                } else {
                    MoveError.NOT_ADJACENT
                }
            )
        if (!jumpAwareTarget.isInsideBoard()) return MoveResult.Failure(MoveError.NOT_ADJACENT)
        if (BoardTerrain.isOwnDen(piece.owner, jumpAwareTarget)) {
            return MoveResult.Failure(MoveError.INVALID_TERRAIN)
        }

        val fromRiver = BoardTerrain.isRiver(move.from)
        val toRiver = BoardTerrain.isRiver(jumpAwareTarget)
        if (toRiver && piece.type != PieceType.RAT) return MoveResult.Failure(MoveError.INVALID_TERRAIN)
        if (!toRiver && fromRiver && piece.type != PieceType.RAT) return MoveResult.Failure(MoveError.INVALID_TERRAIN)

        val targetPiece = state.board[jumpAwareTarget]
        if (targetPiece != null) {
            if (targetPiece.owner == piece.owner) return MoveResult.Failure(MoveError.TARGET_OCCUPIED_BY_SELF)
            if (!canCapture(piece, targetPiece, move.from, jumpAwareTarget)) {
                return MoveResult.Failure(MoveError.CANNOT_CAPTURE)
            }
        }

        val mutableBoard = state.board.toMutableMap()
        mutableBoard.remove(move.from)
        mutableBoard[jumpAwareTarget] = piece

        val winner = when {
            BoardTerrain.isEnemyDen(piece.owner, jumpAwareTarget) -> piece.owner
            remainingPiecesOwner(mutableBoard, piece.owner.opponent()) == 0 -> piece.owner
            else -> null
        }

        return MoveResult.Success(
            nextState = state.copy(
                board = mutableBoard,
                currentPlayer = if (winner == null) state.currentPlayer.opponent() else state.currentPlayer,
                winner = winner,
                lastMove = Move(move.from, jumpAwareTarget)
            ),
            captured = targetPiece,
            winner = winner
        )
    }

    private fun remainingPiecesOwner(board: Map<Position, Piece>, player: Player): Int {
        return board.values.count { it.owner == player }
    }

    private fun canCapture(attacker: Piece, defender: Piece, from: Position, to: Position): Boolean {
        val attackerInRiver = BoardTerrain.isRiver(from)
        val defenderInRiver = BoardTerrain.isRiver(to)

        if (attacker.type == PieceType.RAT && attackerInRiver && !defenderInRiver) return false
        if (attacker.type != PieceType.RAT && defenderInRiver) return false

        if (BoardTerrain.isEnemyTrap(defender, to)) return true

        if (attacker.type == PieceType.ELEPHANT && defender.type == PieceType.RAT) return false
        if (attacker.type == PieceType.RAT && defender.type == PieceType.ELEPHANT) {
            return !attackerInRiver && !defenderInRiver
        }

        return attacker.type.rank >= defender.type.rank
    }

    private fun normalizeTargetForJump(
        state: GameState,
        piece: Piece,
        move: Move
    ): Position? {
        val deltaRow = move.to.row - move.from.row
        val deltaCol = move.to.col - move.from.col
        val manhattan = kotlin.math.abs(deltaRow) + kotlin.math.abs(deltaCol)
        if (manhattan != 1 && (piece.type != PieceType.LION && piece.type != PieceType.TIGER)) {
            return null
        }
        if (piece.type != PieceType.LION && piece.type != PieceType.TIGER) return move.to

        if (manhattan == 1) {
            return resolveJumpTarget(state, piece, Position(deltaRow, deltaCol), move.to) ?: move.to
        }

        if (deltaRow != 0 && deltaCol != 0) return null
        val stepRow = deltaRow.compareTo(0)
        val stepCol = deltaCol.compareTo(0)
        val adjacent = Position(move.from.row + stepRow, move.from.col + stepCol)
        if (!adjacent.isInsideBoard() || !BoardTerrain.isRiver(adjacent)) return null

        val landing = resolveJumpTarget(state, piece, Position(stepRow, stepCol), adjacent) ?: return null
        return landing.takeIf { it == move.to }
    }

    private fun resolveJumpTarget(
        state: GameState,
        piece: Piece,
        direction: Position,
        basicTarget: Position
    ): Position? {
        if (piece.type != PieceType.LION && piece.type != PieceType.TIGER) return basicTarget
        if (!basicTarget.isInsideBoard()) return null
        if (!BoardTerrain.isRiver(basicTarget)) return basicTarget

        var cursor = basicTarget
        while (cursor.isInsideBoard() && BoardTerrain.isRiver(cursor)) {
            val blocking = state.board[cursor]
            if (blocking?.type == PieceType.RAT) return null
            cursor = Position(cursor.row + direction.row, cursor.col + direction.col)
        }
        return cursor.takeIf { it.isInsideBoard() }
    }
}

