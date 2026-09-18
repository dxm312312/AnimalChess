package com.example.animalchess.ai

import com.example.animalchess.game.BOARD_COLS
import com.example.animalchess.game.BOARD_ROWS
import com.example.animalchess.game.BoardTerrain
import com.example.animalchess.game.CellType
import com.example.animalchess.game.GameDifficulty
import com.example.animalchess.game.GameRuleEngine
import com.example.animalchess.game.GameState
import com.example.animalchess.game.Move
import com.example.animalchess.game.MoveResult
import com.example.animalchess.game.Piece
import com.example.animalchess.game.PieceType
import com.example.animalchess.game.Player
import com.example.animalchess.game.Position
import kotlin.random.Random

class AiEngine(
    private val ruleEngine: GameRuleEngine = GameRuleEngine(),
    seed: Int = 42,
    private val adultThinkBudgetMs: Long = 2_500L
) {
    private val random = Random(seed)

    // 成人难度总时间预算（毫秒）。
    // 注意：AI 必须跑在后台线程，否则会阻塞主线程触发 ANR。
    private val maxAdultDepth = 8
    private val maxQuiescenceDepth = 4
    private val winScore = 1_000_000
    private val ttExact = 0
    private val ttLower = 1
    private val ttUpper = 2
    private val ttMask = 0xFFFF
    private val tt = arrayOfNulls<TtEntry>(ttMask + 1)
    private val killers = Array(maxAdultDepth + maxQuiescenceDepth + 2) { arrayOfNulls<Move>(2) }
    private val zobristPieces = Array(BOARD_ROWS) {
        Array(BOARD_COLS) {
            Array(2) { LongArray(enumValues<PieceType>().size) }
        }
    }
    private val zobristSide: Long
    private val trapCells = setOf(CellType.RED_TRAP, CellType.BLUE_TRAP)

    private class TimeBudgetExceeded : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class TtEntry(
        val hash: Long,
        val depth: Int,
        val score: Int,
        val flag: Int,
        val move: Move?
    )

    init {
        val zobristRandom = Random(seed.toLong() xor 2654435761L)
        val pieceTypeCount = enumValues<PieceType>().size
        for (row in 0 until BOARD_ROWS) {
            for (col in 0 until BOARD_COLS) {
                for (owner in 0..1) {
                    for (type in 0 until pieceTypeCount) {
                        zobristPieces[row][col][owner][type] = zobristRandom.nextLong()
                    }
                }
            }
        }
        zobristSide = zobristRandom.nextLong()
    }

    fun chooseMove(state: GameState, difficulty: GameDifficulty, aiPlayer: Player): Move? {
        val allMoves = allLegalMoves(state, aiPlayer)
        if (allMoves.isEmpty()) return null
        return try {
            when (difficulty) {
                GameDifficulty.CHILD -> chooseChildMove(state, allMoves)
                GameDifficulty.TEEN -> chooseByOnePly(state, allMoves, aiPlayer)
                GameDifficulty.ADULT -> chooseByMiniMaxTimed(state, aiPlayer, allMoves)
            }
        } catch (_: Throwable) {
            // 任何意外都回退到快速一层搜索，保证不闪退、不卡死
            chooseByOnePly(state, allMoves, aiPlayer)
        }
    }

    private fun allLegalMoves(state: GameState, player: Player): List<Move> {
        if (state.currentPlayer != player || state.winner != null) return emptyList()
        val result = ArrayList<Move>(24)
        for ((pos, piece) in state.board) {
            if (piece.owner != player) continue
            result.addAll(ruleEngine.legalMovesFor(state, pos))
        }
        return result
    }

    private fun chooseChildMove(state: GameState, moves: List<Move>): Move {
        val saferMoves = moves.filter { move ->
            val result = ruleEngine.validateMove(state, move)
            result is MoveResult.Success && result.captured != null
        }
        return (saferMoves.ifEmpty { moves }).random(random)
    }

    private fun chooseByOnePly(
        state: GameState,
        moves: List<Move>,
        aiPlayer: Player,
        adult: Boolean = false
    ): Move {
        var bestMove = moves.first()
        var bestScore = Int.MIN_VALUE
        for (move in moves) {
            val result = ruleEngine.validateMove(state, move)
            val score = if (result is MoveResult.Success) {
                evaluateBoard(result.nextState, aiPlayer, adult)
            } else {
                Int.MIN_VALUE
            }
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
        }
        return bestMove
    }

    private fun chooseByMiniMaxTimed(
        state: GameState,
        aiPlayer: Player,
        rootMoves: List<Move>
    ): Move {
        val deadlineNanos = System.nanoTime() + adultThinkBudgetMs * 1_000_000L
        clearSearchTables()
        // 用成人评估的一层搜索先拿到保底走法，之后再迭代加深。
        var bestMove = chooseByOnePly(state, rootMoves, aiPlayer, adult = true)

        for (depth in 2..maxAdultDepth) {
            if (System.nanoTime() >= deadlineNanos) break
            val ttMove = probeTtMove(hashState(state))
            val orderedRootMoves = prioritizeMove(
                orderMoves(state, rootMoves, ply = 0, ttMove = ttMove),
                bestMove
            )
            var depthBestMove = bestMove
            var depthBestScore = Int.MIN_VALUE
            var completedAllRootMoves = true
            var localAlpha = Int.MIN_VALUE
            try {
                for (move in orderedRootMoves) {
                    checkDeadline(deadlineNanos)
                    val result = ruleEngine.validateMove(state, move)
                    if (result !is MoveResult.Success) continue
                    val score = minimax(
                        state = result.nextState,
                        depth = depth - 1,
                        maximizing = false,
                        aiPlayer = aiPlayer,
                        alpha = localAlpha,
                        beta = Int.MAX_VALUE,
                        deadlineNanos = deadlineNanos,
                        ply = 1
                    )
                    if (score > depthBestScore) {
                        depthBestScore = score
                        depthBestMove = move
                    }
                    if (score > localAlpha) localAlpha = score
                }
            } catch (_: TimeBudgetExceeded) {
                completedAllRootMoves = false
            }
            // 只有完整跑完该深度的所有根走法，才接受该深度的结果，避免拿到"只看了一半"的错误最优解
            if (completedAllRootMoves) {
                bestMove = depthBestMove
                storeTt(hashState(state), depth, depthBestScore, ttExact, bestMove)
            } else {
                break
            }
        }
        return bestMove
    }

    private fun clearSearchTables() {
        tt.fill(null)
        for (slot in killers) {
            slot[0] = null
            slot[1] = null
        }
    }

    private fun checkDeadline(deadlineNanos: Long) {
        if (System.nanoTime() >= deadlineNanos) throw TimeBudgetExceeded()
    }

    private fun minimax(
        state: GameState,
        depth: Int,
        maximizing: Boolean,
        aiPlayer: Player,
        alpha: Int,
        beta: Int,
        deadlineNanos: Long,
        ply: Int
    ): Int {
        checkDeadline(deadlineNanos)
        if (state.winner != null) return evaluateBoard(state, aiPlayer, adult = true)
        if (depth == 0) {
            return quiescence(state, maximizing, aiPlayer, alpha, beta, deadlineNanos, maxQuiescenceDepth)
        }

        val hash = hashState(state)
        val probed = probeTt(hash, depth, alpha, beta)
        if (probed?.usableScore == true) return probed.score

        val currentPlayer = if (maximizing) aiPlayer else aiPlayer.opponent()
        val playerTurnState = if (state.currentPlayer == currentPlayer) {
            state
        } else {
            state.copy(currentPlayer = currentPlayer)
        }
        val moves = allLegalMoves(playerTurnState, currentPlayer)
        if (moves.isEmpty()) return evaluateBoard(state, aiPlayer, adult = true)
        val orderedMoves = orderMoves(playerTurnState, moves, ply, probed?.move)

        var localAlpha = alpha
        var localBeta = beta
        var bestMove = orderedMoves.first()
        val score = if (maximizing) {
            var best = Int.MIN_VALUE
            for (move in orderedMoves) {
                val result = ruleEngine.validateMove(playerTurnState, move)
                if (result !is MoveResult.Success) continue
                val child = minimax(
                    result.nextState, depth - 1, false, aiPlayer, localAlpha, localBeta, deadlineNanos, ply + 1
                )
                if (child > best) {
                    best = child
                    bestMove = move
                }
                if (best > localAlpha) localAlpha = best
                if (localBeta <= localAlpha) {
                    rememberKiller(ply, playerTurnState, move)
                    break
                }
            }
            if (best == Int.MIN_VALUE) evaluateBoard(state, aiPlayer, adult = true) else best
        } else {
            var best = Int.MAX_VALUE
            for (move in orderedMoves) {
                val result = ruleEngine.validateMove(playerTurnState, move)
                if (result !is MoveResult.Success) continue
                val child = minimax(
                    result.nextState, depth - 1, true, aiPlayer, localAlpha, localBeta, deadlineNanos, ply + 1
                )
                if (child < best) {
                    best = child
                    bestMove = move
                }
                if (best < localBeta) localBeta = best
                if (localBeta <= localAlpha) {
                    rememberKiller(ply, playerTurnState, move)
                    break
                }
            }
            if (best == Int.MAX_VALUE) evaluateBoard(state, aiPlayer, adult = true) else best
        }

        val flag = when {
            score <= alpha -> ttUpper
            score >= beta -> ttLower
            else -> ttExact
        }
        storeTt(hash, depth, score, flag, bestMove)
        return score
    }

    private fun quiescence(
        state: GameState,
        maximizing: Boolean,
        aiPlayer: Player,
        alpha: Int,
        beta: Int,
        deadlineNanos: Long,
        qDepth: Int
    ): Int {
        checkDeadline(deadlineNanos)
        val standPat = evaluateBoard(state, aiPlayer, adult = true)
        if (qDepth == 0 || state.winner != null) return standPat

        val currentPlayer = if (maximizing) aiPlayer else aiPlayer.opponent()
        val playerTurnState = if (state.currentPlayer == currentPlayer) {
            state
        } else {
            state.copy(currentPlayer = currentPlayer)
        }
        val tacticalMoves = allLegalMoves(playerTurnState, currentPlayer)
            .filter { isTacticalMove(playerTurnState, it) }
        val mustSearch = tacticalMoves.any { isDenEntry(playerTurnState, it) }

        var localAlpha = alpha
        var localBeta = beta
        return if (maximizing) {
            if (!mustSearch && standPat >= localBeta) return standPat
            var best = standPat
            if (standPat > localAlpha) localAlpha = standPat
            if (tacticalMoves.isEmpty()) return best
            for (move in orderMoves(playerTurnState, tacticalMoves, ply = 0, ttMove = null)) {
                val result = ruleEngine.validateMove(playerTurnState, move)
                if (result !is MoveResult.Success) continue
                val score = quiescence(
                    result.nextState, false, aiPlayer, localAlpha, localBeta, deadlineNanos, qDepth - 1
                )
                if (score > best) best = score
                if (best > localAlpha) localAlpha = best
                if (localBeta <= localAlpha) break
            }
            best
        } else {
            if (!mustSearch && standPat <= localAlpha) return standPat
            var best = standPat
            if (standPat < localBeta) localBeta = standPat
            if (tacticalMoves.isEmpty()) return best
            for (move in orderMoves(playerTurnState, tacticalMoves, ply = 0, ttMove = null)) {
                val result = ruleEngine.validateMove(playerTurnState, move)
                if (result !is MoveResult.Success) continue
                val score = quiescence(
                    result.nextState, true, aiPlayer, localAlpha, localBeta, deadlineNanos, qDepth - 1
                )
                if (score < best) best = score
                if (best < localBeta) localBeta = best
                if (localBeta <= localAlpha) break
            }
            best
        }
    }

    private fun orderMoves(state: GameState, moves: List<Move>, ply: Int, ttMove: Move?): List<Move> {
        if (moves.size <= 1) return moves
        return moves.sortedByDescending { move ->
            when {
                ttMove != null && move == ttMove -> 1_000_000
                isDenEntry(state, move) -> 900_000
                else -> {
                    val victim = state.board[move.to]
                    val attacker = state.board[move.from]
                    if (victim != null && attacker != null && victim.owner != attacker.owner) {
                        100_000 + victim.type.rank * 10 - attacker.type.rank
                    } else if (isKiller(ply, move)) {
                        80_000
                    } else {
                        0
                    }
                }
            }
        }
    }

    private fun prioritizeMove(moves: List<Move>, preferred: Move): List<Move> {
        if (moves.size <= 1 || moves.first() == preferred) return moves
        val index = moves.indexOf(preferred)
        if (index <= 0) return moves
        val reordered = ArrayList<Move>(moves.size)
        reordered.add(preferred)
        for (i in moves.indices) {
            if (i != index) reordered.add(moves[i])
        }
        return reordered
    }

    private fun isTacticalMove(state: GameState, move: Move): Boolean {
        if (isDenEntry(state, move)) return true
        val attacker = state.board[move.from] ?: return false
        val victim = state.board[move.to]
        return victim != null && victim.owner != attacker.owner
    }

    private fun isDenEntry(state: GameState, move: Move): Boolean {
        val piece = state.board[move.from] ?: return false
        return BoardTerrain.isEnemyDen(piece.owner, move.to)
    }

    private fun rememberKiller(ply: Int, state: GameState, move: Move) {
        if (ply !in killers.indices) return
        if (isTacticalMove(state, move)) return
        val slot = killers[ply]
        if (slot[0] == move) return
        slot[1] = slot[0]
        slot[0] = move
    }

    private fun isKiller(ply: Int, move: Move): Boolean {
        if (ply !in killers.indices) return false
        val slot = killers[ply]
        return slot[0] == move || slot[1] == move
    }

    private fun hashState(state: GameState): Long {
        var hash = 0L
        for ((position, piece) in state.board) {
            val ownerIndex = if (piece.owner == Player.RED) 0 else 1
            hash = hash xor zobristPieces[position.row][position.col][ownerIndex][piece.type.ordinal]
        }
        if (state.currentPlayer == Player.BLUE) hash = hash xor zobristSide
        return hash
    }

    private fun storeTt(hash: Long, depth: Int, score: Int, flag: Int, move: Move?) {
        val index = hash.toInt() and ttMask
        val current = tt[index]
        if (current == null || depth >= current.depth) {
            tt[index] = TtEntry(hash, depth, score, flag, move)
        }
    }

    private class ProbeResult(
        val score: Int,
        val move: Move?,
        val usableScore: Boolean
    )

    private fun probeTt(hash: Long, depth: Int, alpha: Int, beta: Int): ProbeResult? {
        val entry = tt[hash.toInt() and ttMask] ?: return null
        if (entry.hash != hash) return null
        if (entry.depth < depth) return ProbeResult(0, entry.move, usableScore = false)
        val usable = when (entry.flag) {
            ttExact -> true
            ttLower -> entry.score >= beta
            ttUpper -> entry.score <= alpha
            else -> false
        }
        return ProbeResult(entry.score, entry.move, usableScore = usable)
    }

    private fun probeTtMove(hash: Long): Move? {
        val entry = tt[hash.toInt() and ttMask] ?: return null
        return if (entry.hash == hash) entry.move else null
    }

    // 评估函数：纯静态计算，绝不枚举合法移动。
    // 青少年沿用原公式；成人降低全员冲穴、加强近穴防守，并惩罚悬子。
    private fun evaluateBoard(state: GameState, aiPlayer: Player, adult: Boolean = false): Int {
        if (state.winner == aiPlayer) return winScore
        if (state.winner == aiPlayer.opponent()) return -winScore

        val enemyPlayer = aiPlayer.opponent()
        val enemyDen = if (aiPlayer == Player.RED) BoardTerrain.blueDen else BoardTerrain.redDen
        val selfDen = if (aiPlayer == Player.RED) BoardTerrain.redDen else BoardTerrain.blueDen
        val selfTraps = ownTrapPositions(aiPlayer)
        val enemyTraps = ownTrapPositions(enemyPlayer)
        val selfDefenseRing = defenseRing(aiPlayer)

        var score = 0
        var aiMaterial = 0
        var enemyMaterial = 0
        var closestAiToEnemyDen = Int.MAX_VALUE
        var closestEnemyToSelfDen = Int.MAX_VALUE
        var closestAiToSelfDen = Int.MAX_VALUE
        var defendersInRing = 0
        var aiElephantPos: Position? = null
        val enemyRatPositions = ArrayList<Position>(2)

        for ((position, piece) in state.board) {
            val distanceToEnemyDen = manhattan(position, enemyDen)
            val distanceToSelfDen = manhattan(position, selfDen)
            val ownerSign = if (piece.owner == aiPlayer) 1 else -1

            val material = pieceValue(piece.type)
            val advanceBonus = if (adult) {
                adultAdvanceBonus(piece.type, distanceToEnemyDen)
            } else {
                (18 - distanceToEnemyDen) * attackWeight(piece.type)
            }
            val retreatPenalty = if (adult) 0 else distanceToSelfDen * 2
            val terrainBonus = when {
                position in enemyTraps && piece.owner == aiPlayer -> 90
                position in selfTraps && piece.owner == aiPlayer -> defensiveTrapBonus(piece.type)
                BoardTerrain.cellTypeAt(position) == CellType.RIVER && piece.type == PieceType.RAT -> 10
                BoardTerrain.cellTypeAt(position) in trapCells -> -30
                else -> 0
            }
            score += ownerSign * (material + advanceBonus - retreatPenalty + terrainBonus)

            if (piece.owner == aiPlayer) {
                aiMaterial += material
                if (distanceToSelfDen < closestAiToSelfDen) closestAiToSelfDen = distanceToSelfDen
                if (distanceToEnemyDen < closestAiToEnemyDen) closestAiToEnemyDen = distanceToEnemyDen
                if (position in selfDefenseRing) defendersInRing++
                if (piece.type == PieceType.ELEPHANT) aiElephantPos = position
            } else {
                enemyMaterial += material
                if (distanceToSelfDen < closestEnemyToSelfDen) closestEnemyToSelfDen = distanceToSelfDen
                if (piece.type == PieceType.RAT) enemyRatPositions.add(position)
            }
        }

        val attackWinProbability = estimateAttackWinProbability(
            aiMaterial = aiMaterial,
            enemyMaterial = enemyMaterial,
            closestAiToEnemyDen = closestAiToEnemyDen,
            closestEnemyToSelfDen = closestEnemyToSelfDen,
            defendersInRing = defendersInRing
        )

        score += if (adult) {
            adultDenDefenseScore(
                closestEnemyToSelfDen = closestEnemyToSelfDen,
                closestAiToSelfDen = closestAiToSelfDen,
                defendersInRing = defendersInRing,
                attackWinProbability = attackWinProbability
            )
        } else {
            denDefenseScore(
                closestEnemyToSelfDen = closestEnemyToSelfDen,
                closestAiToSelfDen = closestAiToSelfDen,
                defendersInRing = defendersInRing,
                attackWinProbability = attackWinProbability
            )
        }

        score += elephantSafetyScore(
            elephantPos = aiElephantPos,
            enemyRatPositions = enemyRatPositions,
            ownPieces = state.board.filterValues { it.owner == aiPlayer }.keys
        )

        if (adult) {
            score += hangingScore(state, aiPlayer)
        }

        return score
    }

    private fun adultAdvanceBonus(type: PieceType, distanceToEnemyDen: Int): Int {
        val distScore = 12 - distanceToEnemyDen.coerceAtMost(12)
        val weight = when (type) {
            PieceType.RAT -> 4
            PieceType.CAT, PieceType.DOG -> 1
            PieceType.WOLF, PieceType.LEOPARD -> 2
            PieceType.TIGER, PieceType.LION -> 6
            PieceType.ELEPHANT -> 3
        }
        return distScore * weight
    }

    private fun hangingScore(state: GameState, aiPlayer: Player): Int {
        var score = 0
        for ((position, piece) in state.board) {
            val attackerCount = adjacentAttackers(state, position, piece)
            if (attackerCount == 0) continue
            val defenderCount = adjacentDefenders(state, position, piece)
            if (defenderCount >= attackerCount) continue
            val penalty = pieceValue(piece.type) / 2
            score += if (piece.owner == aiPlayer) -penalty else penalty
        }
        return score
    }

    private fun adjacentAttackers(state: GameState, target: Position, defender: Piece): Int {
        var count = 0
        for (from in neighborPositions(target)) {
            val attacker = state.board[from] ?: continue
            if (attacker.owner == defender.owner) continue
            if (canAttack(attacker, from, defender, target)) count++
        }
        return count
    }

    private fun adjacentDefenders(state: GameState, target: Position, defender: Piece): Int {
        var count = 0
        for (from in neighborPositions(target)) {
            val ally = state.board[from] ?: continue
            if (ally.owner != defender.owner) continue
            count++
        }
        return count
    }

    private fun canAttack(attacker: Piece, from: Position, defender: Piece, to: Position): Boolean {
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

    private fun denDefenseScore(
        closestEnemyToSelfDen: Int,
        closestAiToSelfDen: Int,
        defendersInRing: Int,
        attackWinProbability: Double
    ): Int {
        if (closestEnemyToSelfDen == Int.MAX_VALUE) return 0

        // 胜率高就少防守（更偏进攻）；胜率低就加强守门。
        val defenseScale = when {
            attackWinProbability >= 0.78 -> 0.20
            attackWinProbability >= 0.68 -> 0.45
            else -> 1.0
        }

        var score = 0
        if (closestEnemyToSelfDen <= 5) {
            score -= ((6 - closestEnemyToSelfDen) * 120 * defenseScale).toInt()
        }
        if (closestEnemyToSelfDen <= 3 && defendersInRing == 0) {
            score -= (600 * defenseScale).toInt()
        }
        if (closestAiToSelfDen > closestEnemyToSelfDen) {
            score -= ((closestAiToSelfDen - closestEnemyToSelfDen) * 140 * defenseScale).toInt()
        }
        if (defendersInRing > 0) {
            score += (defendersInRing * 70 * defenseScale).toInt()
        }
        return score
    }

    private fun adultDenDefenseScore(
        closestEnemyToSelfDen: Int,
        closestAiToSelfDen: Int,
        defendersInRing: Int,
        attackWinProbability: Double
    ): Int {
        if (closestEnemyToSelfDen == Int.MAX_VALUE) return 0

        // 成人即使局面占优也不把守门降到接近零，避免被偷家。
        val defenseScale = when {
            attackWinProbability >= 0.78 -> 0.55
            attackWinProbability >= 0.68 -> 0.75
            else -> 1.0
        }

        val threat = when {
            closestEnemyToSelfDen <= 1 -> 2200
            closestEnemyToSelfDen == 2 -> 1100
            closestEnemyToSelfDen == 3 -> 520
            closestEnemyToSelfDen <= 5 -> 220
            else -> 0
        }
        var score = -(threat * defenseScale).toInt()
        if (closestEnemyToSelfDen <= 3 && defendersInRing == 0) {
            score -= (800 * defenseScale).toInt()
        }
        if (closestAiToSelfDen > closestEnemyToSelfDen) {
            score -= ((closestAiToSelfDen - closestEnemyToSelfDen) * 160 * defenseScale).toInt()
        }
        if (defendersInRing > 0) {
            score += (defendersInRing * 90 * defenseScale).toInt()
        }
        return score
    }

    private fun estimateAttackWinProbability(
        aiMaterial: Int,
        enemyMaterial: Int,
        closestAiToEnemyDen: Int,
        closestEnemyToSelfDen: Int,
        defendersInRing: Int
    ): Double {
        val materialEdge = (aiMaterial - enemyMaterial).toDouble() / 900.0
        val attackTempo = ((12 - closestAiToEnemyDen.coerceAtMost(12)).toDouble() / 12.0) * 0.9
        val enemyCounterThreat = if (closestEnemyToSelfDen == Int.MAX_VALUE) {
            0.0
        } else {
            ((12 - closestEnemyToSelfDen.coerceAtMost(12)).toDouble() / 12.0) * 0.8
        }
        val defenseReady = defendersInRing.coerceAtMost(3) * 0.15
        val raw = 0.50 + materialEdge + attackTempo + defenseReady - enemyCounterThreat
        return raw.coerceIn(0.0, 1.0)
    }

    private fun elephantSafetyScore(
        elephantPos: Position?,
        enemyRatPositions: List<Position>,
        ownPieces: Set<Position>
    ): Int {
        if (elephantPos == null || enemyRatPositions.isEmpty()) return 0

        val minRatDistance = enemyRatPositions.minOf { manhattan(elephantPos, it) }
        val adjacentSupport = neighborPositions(elephantPos).count { it in ownPieces }

        var score = 0
        score += when {
            minRatDistance <= 1 -> -520
            minRatDistance == 2 -> -260
            minRatDistance == 3 -> -120
            else -> 0
        }
        if (minRatDistance <= 2 && adjacentSupport == 0) {
            score -= 140
        }
        if (BoardTerrain.cellTypeAt(elephantPos) in trapCells) {
            score -= 80
        }
        return score
    }

    private fun ownTrapPositions(player: Player): Set<Position> {
        return if (player == Player.RED) {
            setOf(Position(8, 2), Position(8, 4), Position(7, 3))
        } else {
            setOf(Position(0, 2), Position(0, 4), Position(1, 3))
        }
    }

    private fun defenseRing(player: Player): Set<Position> {
        val den = if (player == Player.RED) BoardTerrain.redDen else BoardTerrain.blueDen
        return buildSet {
            add(den)
            addAll(ownTrapPositions(player))
            addAll(neighborPositions(den))
        }
    }

    private fun neighborPositions(position: Position): List<Position> {
        return listOf(
            Position(position.row - 1, position.col),
            Position(position.row + 1, position.col),
            Position(position.row, position.col - 1),
            Position(position.row, position.col + 1)
        ).filter { it.isInsideBoard() }
    }

    private fun pieceValue(type: PieceType): Int {
        return when (type) {
            PieceType.RAT -> 190
            PieceType.CAT -> 250
            PieceType.DOG -> 310
            PieceType.WOLF -> 390
            PieceType.LEOPARD -> 470
            PieceType.TIGER -> 620
            PieceType.LION -> 690
            PieceType.ELEPHANT -> 760
        }
    }

    private fun attackWeight(type: PieceType): Int {
        return when (type) {
            PieceType.RAT -> 3
            PieceType.CAT -> 4
            PieceType.DOG -> 5
            PieceType.WOLF -> 6
            PieceType.LEOPARD -> 7
            PieceType.TIGER -> 11
            PieceType.LION -> 12
            PieceType.ELEPHANT -> 10
        }
    }

    private fun defensiveTrapBonus(type: PieceType): Int {
        return when (type) {
            PieceType.CAT, PieceType.DOG -> 140
            PieceType.WOLF, PieceType.LEOPARD -> 100
            else -> 70
        }
    }

    private fun manhattan(a: Position, b: Position): Int {
        return kotlin.math.abs(a.row - b.row) + kotlin.math.abs(a.col - b.col)
    }
}
