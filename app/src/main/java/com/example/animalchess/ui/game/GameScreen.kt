package com.example.animalchess.ui.game

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.animalchess.R
import com.example.animalchess.game.BOARD_COLS
import com.example.animalchess.game.BOARD_ROWS
import com.example.animalchess.game.BoardTerrain
import com.example.animalchess.game.CellType
import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.Piece
import com.example.animalchess.game.PieceType
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import kotlinx.coroutines.delay

@Composable
fun AnimalChessApp(viewModel: GameViewModel = viewModel()) {
    var selectedDifficulty by remember { mutableStateOf<GameDifficulty?>(null) }
    if (selectedDifficulty == null) {
        DifficultyPicker { difficulty ->
            selectedDifficulty = difficulty
            viewModel.startNewGame(difficulty)
        }
    } else {
        GameScreen(
            uiState = viewModel.uiState,
            onCellClick = viewModel::onCellClick,
            onRestart = { selectedDifficulty = null }
        )
    }
}

@Composable
private fun DifficultyPicker(onSelected: (GameDifficulty) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("斗兽棋", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("选择AI难度", modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        Button(onClick = { onSelected(GameDifficulty.CHILD) }, modifier = Modifier.fillMaxWidth()) { Text("儿童模式") }
        Button(
            onClick = { onSelected(GameDifficulty.TEEN) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) { Text("青少年模式") }
        Button(
            onClick = { onSelected(GameDifficulty.ADULT) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) { Text("成人模式") }
    }
}

@Composable
private fun GameScreen(
    uiState: GameUiState,
    onCellClick: (Position) -> Unit,
    onRestart: () -> Unit
) {
    var previousBoard by remember { mutableStateOf(uiState.gameState.board) }
    var captureImpactPosition by remember { mutableStateOf<Position?>(null) }
    val soundPlayer = rememberGameSoundPlayer()

    LaunchedEffect(uiState.gameState.lastMove, uiState.gameState.board) {
        val lastMove = uiState.gameState.lastMove
        var isCapture = false
        captureImpactPosition = if (lastMove != null) {
            val previousTargetPiece = previousBoard[lastMove.to]
            val currentTargetPiece = uiState.gameState.board[lastMove.to]
            if (
                previousTargetPiece != null &&
                currentTargetPiece != null &&
                previousTargetPiece.owner != currentTargetPiece.owner
            ) {
                isCapture = true
                lastMove.to
            } else {
                null
            }
        } else {
            null
        }
        if (lastMove != null) {
            if (isCapture) {
                soundPlayer.playCapture()
            } else {
                soundPlayer.playMove()
            }
        }
        previousBoard = uiState.gameState.board
    }
    LaunchedEffect(uiState.gameState.winner) {
        when (uiState.gameState.winner) {
            Player.RED -> soundPlayer.playWin()
            Player.BLUE -> soundPlayer.playLose()
            null -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("当前回合：${if (uiState.gameState.currentPlayer == Player.RED) "你" else "AI"}")
                Text(uiState.message)
                if (uiState.gameState.winner != null) {
                    Text(
                        text = "胜利方：${if (uiState.gameState.winner == Player.RED) "你" else "AI"}",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        BoardComposable(
            uiState = uiState,
            onCellClick = onCellClick,
            captureImpactPosition = captureImpactPosition,
            lastMoveDestination = uiState.gameState.lastMove?.to,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(BOARD_COLS.toFloat() / BOARD_ROWS.toFloat())
        )
        Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
            Text("返回难度选择")
        }
    }
}

@Composable
private fun rememberGameSoundPlayer(): GameSoundPlayer {
    val player = remember { GameSoundPlayer() }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    return player
}

private class GameSoundPlayer {
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)

    fun playMove() {
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
    }

    fun playCapture() {
        tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 140)
    }

    suspend fun playWin() {
        tone.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 140)
        delay(160)
        tone.startTone(ToneGenerator.TONE_CDMA_HIGH_SS, 220)
    }

    suspend fun playLose() {
        tone.startTone(ToneGenerator.TONE_CDMA_LOW_L, 180)
        delay(200)
        tone.startTone(ToneGenerator.TONE_CDMA_LOW_PBX_L, 260)
    }

    fun release() {
        tone.release()
    }
}

@Composable
private fun BoardComposable(
    uiState: GameUiState,
    onCellClick: (Position) -> Unit,
    captureImpactPosition: Position?,
    lastMoveDestination: Position?,
    modifier: Modifier = Modifier
) {
    val boardShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(boardShape)
            .background(Color(0xFFE6D2A5))
            .border(3.dp, Color(0xFFB0783A), boardShape)
            .padding(3.dp)
    ) {
        for (row in 0 until BOARD_ROWS) {
            Row(modifier = Modifier.weight(1f)) {
                for (col in 0 until BOARD_COLS) {
                    val position = Position(row, col)
                    val piece = uiState.gameState.board[position]
                    val isSelected = uiState.selected == position
                    val isTarget = position in uiState.legalTargets
                    CellComposable(
                        position = position,
                        piece = piece,
                        isSelected = isSelected,
                        isTarget = isTarget,
                        isCaptureImpact = captureImpactPosition == position,
                        isLastMoveDestination = lastMoveDestination == position,
                        onClick = { onCellClick(position) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CellComposable(
    position: Position,
    piece: Piece?,
    isSelected: Boolean,
    isTarget: Boolean,
    isCaptureImpact: Boolean,
    isLastMoveDestination: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember(position, piece) { Animatable(0.92f) }
    val movePulseScale = remember(position) { Animatable(1f) }
    val captureFlashAlpha = remember(position) { Animatable(0f) }
    val shockwaveProgress = remember(position) { Animatable(0f) }

    LaunchedEffect(piece) {
        scaleAnim.snapTo(0.92f)
        scaleAnim.animateTo(1f, animationSpec = spring(stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(isLastMoveDestination) {
        if (isLastMoveDestination && piece != null) {
            movePulseScale.snapTo(0.8f)
            movePulseScale.animateTo(1.08f, animationSpec = tween(140))
            movePulseScale.animateTo(1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
        }
    }
    LaunchedEffect(isCaptureImpact) {
        if (isCaptureImpact) {
            captureFlashAlpha.snapTo(0.62f)
            shockwaveProgress.snapTo(0f)
            shockwaveProgress.animateTo(1f, animationSpec = tween(450))
            captureFlashAlpha.animateTo(0f, animationSpec = tween(520))
        }
    }

    val cellType = BoardTerrain.cellTypeAt(position)
    val highlightColor = when {
        isSelected -> Color(0xFFFFE66D).copy(alpha = 0.7f)
        isTarget -> Color(0xFF81C784).copy(alpha = 0.65f)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .border(1.dp, Color(0xFF8D6E63))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val terrainTextureRes = if (cellType == CellType.RIVER) {
            R.drawable.board_water
        } else {
            R.drawable.board_grass
        }
        Image(
            painter = painterResource(id = terrainTextureRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = if (cellType == CellType.RIVER) 0.9f else 1f
        )

        when (cellType) {
            CellType.RED_TRAP, CellType.BLUE_TRAP -> {
                Image(
                    painter = painterResource(id = R.drawable.board_trap),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp),
                    contentScale = ContentScale.Fit,
                    alpha = 0.92f
                )
            }

            CellType.RED_DEN, CellType.BLUE_DEN -> {
                Image(
                    painter = painterResource(id = R.drawable.board_den),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    contentScale = ContentScale.Fit,
                    alpha = 0.96f
                )
            }

            else -> Unit
        }

        if (highlightColor != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(highlightColor)
            )
        }

        if (piece != null) {
            CartoonPiece(
                piece = piece,
                position = position,
                isMoveImpact = isLastMoveDestination,
                isAttackImpact = isCaptureImpact,
                modifier = Modifier.scale(scaleAnim.value * movePulseScale.value)
            )
        }

        if (captureFlashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFE53935).copy(alpha = captureFlashAlpha.value))
            )
        }
        if (shockwaveProgress.value > 0f && shockwaveProgress.value < 1f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (size.minDimension * 0.15f) + (size.minDimension * 0.45f * shockwaveProgress.value)
                drawCircle(
                    color = Color(0xFFFFF59D).copy(alpha = (1f - shockwaveProgress.value) * 0.9f),
                    radius = radius,
                    style = Stroke(width = size.minDimension * 0.06f)
                )
            }
        }
    }
}

@Composable
private fun CartoonPiece(
    piece: Piece,
    position: Position,
    isMoveImpact: Boolean,
    isAttackImpact: Boolean,
    modifier: Modifier = Modifier
) {
    val ownerRingColor = if (piece.owner == Player.RED) Color(0xFFE57373) else Color(0xFF64B5F6)
    val infinite = rememberInfiniteTransition(label = "pieceIdle")
    val phaseOffsetMs = remember(position, piece.type, piece.owner) {
        ((position.row * 97 + position.col * 31 + piece.type.ordinal * 41 + if (piece.owner == Player.RED) 17 else 53) % 900)
    }
    val idleScale by infinite.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1400
                0.98f at 0
                1.02f at 700
                0.98f at 1400
            },
            initialStartOffset = StartOffset(phaseOffsetMs)
        ),
        label = "pieceIdleScale"
    )
    val stateScale = remember(position, piece.type, piece.owner) { Animatable(1f) }
    val stateRotation = remember(position, piece.type, piece.owner) { Animatable(0f) }

    LaunchedEffect(isMoveImpact, isAttackImpact) {
        stateScale.snapTo(1f)
        stateRotation.snapTo(0f)
        when {
            isAttackImpact -> {
                stateScale.animateTo(1.22f, animationSpec = tween(80))
                stateRotation.animateTo(12f, animationSpec = tween(80))
                stateScale.animateTo(0.9f, animationSpec = tween(90))
                stateRotation.animateTo(-10f, animationSpec = tween(90))
                stateScale.animateTo(1f, animationSpec = spring(stiffness = Spring.StiffnessMedium))
                stateRotation.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            }
            isMoveImpact -> {
                stateScale.animateTo(1.15f, animationSpec = tween(110))
                stateRotation.animateTo(5f, animationSpec = tween(90))
                stateScale.animateTo(1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                stateRotation.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessLow))
            }
        }
    }

    Box(
        modifier = modifier
            .scale(idleScale * stateScale.value)
            .rotate(stateRotation.value)
            .size(34.dp)
            .background(
                color = Color.White,
                shape = CircleShape
            )
            .border(2.dp, ownerRingColor, CircleShape)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = pieceImageRes(piece.type)),
            contentDescription = piece.type.label,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}

private fun pieceImageRes(type: PieceType): Int = when (type) {
    PieceType.ELEPHANT -> R.drawable.piece_elephant
    PieceType.LION -> R.drawable.piece_lion
    PieceType.TIGER -> R.drawable.piece_tiger
    PieceType.LEOPARD -> R.drawable.piece_leopard
    PieceType.WOLF -> R.drawable.piece_wolf
    PieceType.DOG -> R.drawable.piece_dog
    PieceType.CAT -> R.drawable.piece_cat
    PieceType.RAT -> R.drawable.piece_rat
}

