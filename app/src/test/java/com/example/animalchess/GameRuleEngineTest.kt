package com.example.animalchess

import com.example.animalchess.game.GameRuleEngine
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Move
import com.example.animalchess.game.MoveResult
import com.example.animalchess.game.Piece
import com.example.animalchess.game.PieceType
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRuleEngineTest {
    private val engine = GameRuleEngine()

    @Test
    fun ratCanCaptureElephantOnLand() {
        val state = GameState(
            board = mapOf(
                Position(4, 0) to Piece(Player.RED, PieceType.RAT),
                Position(3, 0) to Piece(Player.BLUE, PieceType.ELEPHANT)
            ),
            currentPlayer = Player.RED
        )
        val result = engine.validateMove(state, Move(Position(4, 0), Position(3, 0)))
        assertTrue(result is MoveResult.Success)
    }

    @Test
    fun lionCanJumpRiverWhenNoRatBlocks() {
        val state = GameState(
            board = mapOf(Position(3, 0) to Piece(Player.RED, PieceType.LION)),
            currentPlayer = Player.RED
        )
        val result = engine.validateMove(state, Move(Position(3, 0), Position(3, 1)))
        assertTrue(result is MoveResult.Success)
        val success = result as MoveResult.Success
        assertTrue(success.nextState.board.containsKey(Position(3, 3)))
    }

    @Test
    fun steppingIntoEnemyDenWins() {
        val state = GameState(
            board = mapOf(Position(1, 3) to Piece(Player.RED, PieceType.DOG)),
            currentPlayer = Player.RED
        )
        val result = engine.validateMove(state, Move(Position(1, 3), Position(0, 3)))
        assertTrue(result is MoveResult.Success)
        assertEquals(Player.RED, (result as MoveResult.Success).winner)
    }
}

