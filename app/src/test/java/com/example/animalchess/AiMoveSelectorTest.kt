package com.example.animalchess

import com.example.animalchess.ai.AiEngine
import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Move
import com.example.animalchess.game.Piece
import com.example.animalchess.game.PieceType
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AiMoveSelectorTest {
    private val ai = AiEngine(seed = 7)

    @Test
    fun childDifficultyReturnsLegalMove() {
        val state = GameState.initial().copy(currentPlayer = Player.BLUE)
        val move = ai.chooseMove(state, GameDifficulty.CHILD, Player.BLUE)
        assertNotNull(move)
    }

    @Test
    fun adultDifficultyPrefersCaptureWhenObvious() {
        val state = GameState(
            board = mapOf(
                Position(2, 2) to Piece(Player.BLUE, PieceType.TIGER),
                Position(2, 3) to Piece(Player.RED, PieceType.CAT)
            ),
            currentPlayer = Player.BLUE
        )
        val move = ai.chooseMove(state, GameDifficulty.ADULT, Player.BLUE)
        assertEquals(Move(Position(2, 2), Position(2, 3)), move)
    }

    @Test
    fun adultEntersEnemyDenToWin() {
        val state = GameState(
            board = mapOf(
                Position(7, 3) to Piece(Player.BLUE, PieceType.DOG),
                Position(0, 0) to Piece(Player.RED, PieceType.CAT)
            ),
            currentPlayer = Player.BLUE
        )
        val move = ai.chooseMove(state, GameDifficulty.ADULT, Player.BLUE)
        assertEquals(Move(Position(7, 3), Position(8, 3)), move)
    }

    @Test
    fun adultStopsImminentDenEntry() {
        val state = GameState(
            board = mapOf(
                Position(1, 3) to Piece(Player.RED, PieceType.DOG),
                Position(1, 2) to Piece(Player.BLUE, PieceType.WOLF),
                Position(6, 6) to Piece(Player.BLUE, PieceType.TIGER),
                Position(8, 0) to Piece(Player.RED, PieceType.CAT)
            ),
            currentPlayer = Player.BLUE
        )
        val move = ai.chooseMove(state, GameDifficulty.ADULT, Player.BLUE)
        assertEquals(Move(Position(1, 2), Position(1, 3)), move)
    }
}
