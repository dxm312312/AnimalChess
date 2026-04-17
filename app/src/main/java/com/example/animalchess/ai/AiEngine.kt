package com.example.animalchess.ai

import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.GameRuleEngine
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Move
import com.example.animalchess.game.MoveResult
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import kotlin.random.Random

class AiEngine(
    private val ruleEngine: GameRuleEngine = GameRuleEngine(),
    seed: Int = 42
) {
    private val random = Random(seed)

    fun chooseMove(state: GameState, difficulty: GameDifficulty, aiPlayer: Player): Move? {
        val allMoves = allLegalMoves(state, aiPlayer)
        if (allMoves.isEmpty()) return null
        return when (difficulty) {
            GameDifficulty.CHILD -> chooseChildMove(state, allMoves)
            GameDifficulty.TEEN -> chooseByOnePly(state, allMoves, aiPlayer)
            GameDifficulty.ADULT -> chooseByMiniMax(state, aiPlayer, depth = 3)
        }
    }

    private fun allLegalMoves(state: GameState, player: Player): List<Move> {
        if (state.currentPlayer != player || state.winner != null) return emptyList()
        return state.board.keys
            .filter { state.board[it]?.owner == player }
            .flatMap { from -> ruleEngine.legalMovesFor(state, from) }
    }

    private fun chooseChildMove(state: GameState, moves: List<Move>): Move {
        val saferMoves = moves.filter { move ->
            val result = ruleEngine.validateMove(state, move)
            result is MoveResult.Success && result.captured != null
        }
        return (saferMoves.ifEmpty { moves }).random(random)
    }

    private fun chooseByOnePly(state: GameState, moves: List<Move>, aiPlayer: Player): Move {
        return moves.maxByOrNull { move ->
            val result = ruleEngine.validateMove(state, move)
            if (result is MoveResult.Success) {
                evaluateBoard(result.nextState, aiPlayer)
            } else {
                Int.MIN_VALUE
            }
        } ?: moves.first()
    }

    private fun chooseByMiniMax(state: GameState, aiPlayer: Player, depth: Int): Move {
        val moves = allLegalMoves(state, aiPlayer)
        var bestMove = moves.first()
        var bestScore = Int.MIN_VALUE
        for (move in moves) {
            val result = ruleEngine.validateMove(state, move)
            if (result !is MoveResult.Success) continue
            val score = minimax(result.nextState, depth - 1, false, aiPlayer, Int.MIN_VALUE, Int.MAX_VALUE)
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
        }
        return bestMove
    }

    private fun minimax(
        state: GameState,
        depth: Int,
        maximizing: Boolean,
        aiPlayer: Player,
        alpha: Int,
        beta: Int
    ): Int {
        if (depth == 0 || state.winner != null) return evaluateBoard(state, aiPlayer)
        val currentPlayer = if (maximizing) aiPlayer else aiPlayer.opponent()
        val moves = allLegalMoves(state.copy(currentPlayer = currentPlayer), currentPlayer)
        if (moves.isEmpty()) return evaluateBoard(state, aiPlayer)

        var localAlpha = alpha
        var localBeta = beta
        return if (maximizing) {
            var best = Int.MIN_VALUE
            for (move in moves) {
                val result = ruleEngine.validateMove(state.copy(currentPlayer = currentPlayer), move)
                if (result !is MoveResult.Success) continue
                best = maxOf(best, minimax(result.nextState, depth - 1, false, aiPlayer, localAlpha, localBeta))
                localAlpha = maxOf(localAlpha, best)
                if (localBeta <= localAlpha) break
            }
            best
        } else {
            var best = Int.MAX_VALUE
            for (move in moves) {
                val result = ruleEngine.validateMove(state.copy(currentPlayer = currentPlayer), move)
                if (result !is MoveResult.Success) continue
                best = minOf(best, minimax(result.nextState, depth - 1, true, aiPlayer, localAlpha, localBeta))
                localBeta = minOf(localBeta, best)
                if (localBeta <= localAlpha) break
            }
            best
        }
    }

    private fun evaluateBoard(state: GameState, aiPlayer: Player): Int {
        if (state.winner == aiPlayer) return 100_000
        if (state.winner == aiPlayer.opponent()) return -100_000
        return state.board.entries.sumOf { (_, piece) ->
            val base = piece.type.rank * 10
            if (piece.owner == aiPlayer) base else -base
        }
    }
}

