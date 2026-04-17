package com.example.animalchess.game

class GameReducer(
    private val ruleEngine: GameRuleEngine = GameRuleEngine()
) {
    fun applyMove(state: GameState, move: Move): MoveResult {
        if (state.winner != null) {
            return MoveResult.Failure(MoveError.NOT_YOUR_TURN)
        }
        return ruleEngine.validateMove(state, move)
    }
}

