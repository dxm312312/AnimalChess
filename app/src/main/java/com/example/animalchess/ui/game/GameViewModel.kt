package com.example.animalchess.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.animalchess.ai.AiEngine
import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.GameReducer
import com.example.animalchess.game.GameRuleEngine
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Move
import com.example.animalchess.game.MoveError
import com.example.animalchess.game.MoveResult
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class GameUiState(
    val gameState: GameState = GameState.initial(),
    val selected: Position? = null,
    val legalTargets: Set<Position> = emptySet(),
    val difficulty: GameDifficulty = GameDifficulty.CHILD,
    val message: String = "你的回合",
    val aiThinking: Boolean = false,
    val lastError: MoveError? = null
)

class GameViewModel(
    private val reducer: GameReducer = GameReducer(),
    private val ruleEngine: GameRuleEngine = GameRuleEngine(),
    private val aiEngine: AiEngine = AiEngine()
) : ViewModel() {
    var uiState by mutableStateOf(GameUiState())
        private set

    private val humanPlayer = Player.RED
    private val aiPlayer = Player.BLUE

    fun startNewGame(difficulty: GameDifficulty) {
        uiState = GameUiState(
            gameState = GameState.initial(),
            difficulty = difficulty
        )
    }

    fun onCellClick(position: Position) {
        val state = uiState.gameState
        if (state.winner != null || state.currentPlayer != humanPlayer || uiState.aiThinking) return
        val clickedPiece = state.board[position]
        val selected = uiState.selected

        if (selected == null) {
            if (clickedPiece?.owner == humanPlayer) {
                val moves = ruleEngine.legalMovesFor(state, position).map { it.to }.toSet()
                uiState = uiState.copy(selected = position, legalTargets = moves, lastError = null, message = "请选择落子点")
            }
            return
        }

        if (clickedPiece?.owner == humanPlayer) {
            val moves = ruleEngine.legalMovesFor(state, position).map { it.to }.toSet()
            uiState = uiState.copy(selected = position, legalTargets = moves, lastError = null, message = "已切换棋子")
            return
        }

        val result = reducer.applyMove(state, Move(selected, position))
        when (result) {
            is MoveResult.Failure -> {
                uiState = uiState.copy(lastError = result.error, message = "此步无效，请重试")
            }
            is MoveResult.Success -> {
                uiState = uiState.copy(
                    gameState = result.nextState,
                    selected = null,
                    legalTargets = emptySet(),
                    message = if (result.winner == null) "AI 思考中..." else "你获胜了"
                )
                if (result.winner == null) {
                    runAiTurn()
                }
            }
        }
    }

    private fun runAiTurn() {
        viewModelScope.launch {
            uiState = uiState.copy(aiThinking = true, lastError = null)
            delay(350)
            val move = aiEngine.chooseMove(uiState.gameState, uiState.difficulty, aiPlayer)
            if (move == null) {
                uiState = uiState.copy(
                    aiThinking = false,
                    gameState = uiState.gameState.copy(winner = humanPlayer),
                    message = "AI 无路可走，你获胜了"
                )
                return@launch
            }
            when (val aiResult = reducer.applyMove(uiState.gameState, move)) {
                is MoveResult.Failure -> {
                    uiState = uiState.copy(aiThinking = false, message = "AI 出错，跳过回合")
                }
                is MoveResult.Success -> {
                    uiState = uiState.copy(
                        aiThinking = false,
                        gameState = aiResult.nextState,
                        message = if (aiResult.winner == null) "你的回合" else "AI 获胜"
                    )
                }
            }
        }
    }
}

