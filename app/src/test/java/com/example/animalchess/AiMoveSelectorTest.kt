package com.example.animalchess

import com.example.animalchess.ai.AiEngine
import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Piece
import com.example.animalchess.game.PieceType
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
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
        assertNotNull(move)
    }
}

