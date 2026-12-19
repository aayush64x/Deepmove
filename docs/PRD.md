# Product Requirements Document (PRD)
## Chess Improvement Platform

**Version:** 1.2
**Status:** MVP built (phases 1 to 3); open to any player since 1.2; future features listed in section 13
**Product Type:** Self-hosted Web Application (each player runs it on their own computer)
**Primary Goal:** Help any Chess.com player improve, without paying for a Chess.com subscription, through personalized analysis, historical performance tracking, and adaptive training.

> **1.2 change:** the app started as one player's tool (around 500 Elo, aiming for 1500, 10-minute games only). Since 1.2 every player picks their own time classes, rating goal and time zone, advice follows their rating, and each Chess.com username keeps its own data (docs/contracts/players.md). Text below that still speaks of one 500 Elo player describes where the product started. Hosting it for many players with accounts is a possible later step.

---

# 1. Product Overview

## 1.1 Vision

Build a personal chess improvement platform that learns from every game a player plays.

The application automatically imports games from Chess.com, analyzes them using Stockfish, identifies recurring weaknesses, and creates personalized training recommendations using historical game data.

Unlike conventional chess analysis tools that focus on individual games, this application maintains a persistent understanding of the player's strengths, weaknesses, and development over time.

The ultimate objective is to help the player become a stronger chess player through evidence-based, personalized training.

## 1.2 Problem Statement

Most chess players have access to game analysis, but analyzing a game and actually improving are two different things.

Existing analysis tools typically:
- Identify mistakes in individual games.
- Display engine-recommended moves.
- Assign classifications such as inaccuracies, mistakes, and blunders.
- Provide access to generic puzzles and training exercises.

However, they do not necessarily provide a comprehensive understanding of a player's recurring weaknesses across their entire playing history.

A player might repeatedly overlook knight forks, fail to recognize opponent threats, or struggle to convert winning positions without recognizing the recurring pattern.

The application addresses this problem by connecting game analysis, historical pattern recognition, and targeted training.

## 1.3 Product Objectives

1. Automatically collect and analyze the player's chess games.
2. Identify tactical, positional, and strategic weaknesses.
3. Maintain a historical profile of the player's chess performance.
4. Identify recurring mistakes and newly emerging weaknesses.
5. Recommend relevant existing chess puzzles.
6. Provide an AI coach capable of answering questions using actual game history.
7. Measure improvement over time, with a long-term target of reaching 1500 Elo.

## 1.4 Target User

**Primary user:** Any Chess.com player who wants to improve and does not want to pay for a Chess.com subscription. Beginners and club players gain the most, because their games are decided by repeated, trainable mistakes.

Each person runs their own copy. One copy can hold several players: every Chess.com username has its own games and settings (time classes, rating goal, time zone), with no accounts or passwords.

Future versions may be hosted for many players, with real user accounts.

---

# 2. Product Scope

The product consists of six major capabilities:

1. Game Import and Management
2. Chess Engine Analysis
3. Mistake Classification
4. Historical Player Intelligence
5. AI Chess Coach
6. Personalized Training and Progress Tracking

---

# 3. Functional Requirements

## 3.1 Game Import and Management

### Description

The application should automatically retrieve games from Chess.com using its Published Data API.

The player should not need to manually upload PGN files for normal usage.

### Requirements

- Allow the player to enter their Chess.com username.
- Retrieve available game archives.
- Import individual games using PGN data.
- Store game metadata and complete move history.
- Identify previously imported games and prevent duplicates.
- Support incremental synchronization to retrieve newly played games.
- Allow the player to browse and select historical games.

### Game Information

Each game should store:

- Game ID
- Player and opponent usernames
- Player color
- Result
- Time control
- Opening information, when available
- Date played
- Player rating and opponent rating, when available
- PGN
- Number of moves
- Analysis status

### Acceptance Criteria

- A player can connect using a Chess.com username.
- The application imports the latest 20 games.
- Repeated synchronization does not create duplicate games.
- Newly played games can be imported without reprocessing the entire archive.
- Imported games can be opened and replayed.

---

## 3.2 Chess Engine Analysis

### Description

Use Stockfish to analyze imported games and identify objectively unfavorable decisions.

Stockfish will be the primary source of chess position evaluation and recommended moves.

### Requirements

- Analyze each position in an imported game.
- Record evaluation before and after each move.
- Identify the engine's preferred move.
- Calculate evaluation loss associated with the played move.
- Classify moves into:
  - Best moves
  - Good moves
  - Inaccuracies
  - Mistakes
  - Blunders
- Identify significant tactical opportunities.
- Store analysis results for future retrieval.
- Support configurable engine depth and analysis limits.

### Important Design Considerations

Engine evaluation should be performed asynchronously through a background worker rather than inside normal HTTP requests.

The analysis system must account for:
- Player color and evaluation perspective.
- Mate scores.
- Evaluation changes across positions.
- Different analysis depths.
- The possibility that shallow analysis produces misleading conclusions.

Engine classifications should use configurable evaluation-loss thresholds rather than arbitrary fixed assumptions.

### Acceptance Criteria

- Every imported game can be submitted for analysis.
- Each analyzed move has an associated evaluation and best move.
- Mistakes and blunders can be identified from evaluation changes.
- Analysis results remain available after restarting the application.
- The player can inspect the engine's recommended move.

---

## 3.3 Game Review Interface

### Description

Provide an interactive interface for reviewing individual games.

### Requirements

The interface should contain:

**Chessboard**
- Display the current position.
- Allow navigation through the game.
- Highlight the selected move.
- Display recommended engine moves.
- Show relevant move annotations.

**Move List**
- Display all moves.
- Highlight inaccuracies, mistakes, and blunders.
- Allow the player to select any move.
- Display the engine evaluation associated with the selected position.

**Evaluation Bar**
- Display the evaluation of the current position.
- Update when navigating through the game.

**Analysis Panel**
- Display the player's played move.
- Display the engine's recommended move.
- Explain why the played move was unfavorable.
- Show the estimated evaluation loss.
- Display detected tactical or positional patterns when available.

### Acceptance Criteria

- The player can replay an entire game.
- Selecting a move updates the chessboard and evaluation.
- Mistakes are visually distinguishable.
- The player can navigate directly to important mistakes.
- Historical games remain accessible.

---

## 3.4 Mistake Classification System

### Description

The application should go beyond identifying bad moves.

It should attempt to determine the type of mistake and categorize it into meaningful chess concepts.

### Initial Classification Categories

| Category | Examples |
|---|---|
| Tactical blindness | Missed forks, pins, skewers |
| Hanging pieces | Leaving pieces undefended |
| Opponent threat awareness | Failing to recognize threats |
| Calculation | Incorrectly calculating variations |
| King safety | Allowing dangerous attacks |
| Defensive mistakes | Missing defensive resources |
| Positional understanding | Poor piece placement |
| Material management | Unfavorable exchanges |
| Endgame technique | Failure to convert winning positions |
| Opening knowledge | Repeated opening inaccuracies |

### Classification Approach

The system should combine:

1. Stockfish evaluation and principal variations.
2. Deterministic chess-position analysis.
3. Tactical motif detection.
4. LLM-assisted explanations based on actual engine evidence.

The system must distinguish between confirmed tactical patterns and possible interpretations.

For example, an engine may identify that a player missed a winning knight fork. The system can confidently classify the missed tactic as a fork.

However, it should not automatically conclude that the player lacks general threat awareness based on one occurrence.

### Acceptance Criteria

- Significant mistakes receive a category when sufficient evidence exists.
- Each classification is associated with the original game and position.
- The system supports multiple categories for a single mistake when appropriate.
- Uncertain classifications are marked as uncertain rather than presented as facts.

---

## 3.5 Historical Player Intelligence

### Description

This is one of the most important components of the application.

The system must maintain a persistent player profile that evolves as new games are imported and analyzed.

It must not treat every game as an isolated analysis session.

### Requirements

The application should:

- Aggregate mistakes across all analyzed games.
- Identify frequently recurring mistakes.
- Track the frequency and severity of weaknesses.
- Detect new mistake patterns.
- Track improvements and regressions.
- Compare recent performance with historical performance.
- Identify patterns that appear across different tactical situations.
- Reassess weaknesses as new evidence becomes available.

### Example

Consider the following historical mistakes:

- Game 12: Missed a knight fork.
- Game 28: Missed a bishop fork.
- Game 45: Overlooked a discovered attack.
- Game 101: Missed another knight fork.

The application should recognize that these mistakes may share a higher-level pattern: insufficient attention to opponent threats and forcing moves.

This pattern should be supported by actual historical examples.

### Weakness Tracking

Each weakness should track:

- Category
- Number of occurrences
- Number of games containing the weakness
- Severity
- Historical frequency
- Recent frequency
- Confidence level
- First observed date
- Most recent occurrence
- Improvement or regression trend

Frequency should be normalized against games analyzed so that playing more games does not automatically make a weakness appear worse.

### Acceptance Criteria

- The application can identify repeated mistake categories across multiple games.
- The player can inspect the games supporting each weakness.
- The system distinguishes new weaknesses from recurring weaknesses.
- Historical comparisons use consistent metrics.
- Weaknesses can improve, worsen, or disappear over time.
- The application does not permanently label a player based on a small number of mistakes.

---

## 3.6 AI Chess Coach

### Description

The AI coach should function as a persistent chess instructor with access to the player's historical game analysis.

It should answer questions using structured historical evidence rather than relying solely on general chess knowledge.

### Example Questions

**Player Weaknesses**
- What are my biggest weaknesses?
- What mistakes do I make most frequently?
- What is preventing me from reaching 1000 Elo?
- Am I improving at recognizing tactical threats?

**Historical Analysis**
- What mistakes have I repeatedly made this month?
- Compare my last 20 games with the previous 20.
- Show me games where I missed knight forks.
- Have I improved at converting winning positions?

**Training Recommendations**
- What should I practice today?
- Which tactical patterns should I focus on?
- Why am I struggling with endgames?
- What should my next week's training plan look like?

### AI Coach Requirements

- Retrieve relevant game analysis before answering historical questions.
- Reference specific games and positions.
- Explain why a mistake occurred based on observable chess evidence.
- Distinguish confirmed findings from hypotheses.
- Recommend targeted training exercises.
- Track previous coaching insights.
- Update recommendations when new game evidence becomes available.

### Important Architecture Decision

The LLM must not be the primary storage mechanism for player memory.

PostgreSQL will store the player's historical data, weaknesses, and coaching insights.

The AI coach will retrieve relevant information from the database and use it to generate explanations and recommendations.

Changing the LLM provider must not result in losing the player's historical profile.

---

## 3.7 Puzzle and Training System

### Description

The application should recommend existing chess puzzles that target identified weaknesses.

The application will use the Lichess puzzle database rather than generating puzzles.

### Puzzle Source

Lichess Puzzle Database:

https://database.lichess.org/#puzzles

The database contains existing chess puzzles with information such as:
- Puzzle ID
- FEN position
- Solution moves
- Rating
- Popularity
- Tactical themes

### Requirements

- Import and index the Lichess puzzle database.
- Map mistake categories to relevant puzzle themes.
- Recommend puzzles based on the player's weaknesses.
- Filter puzzles by difficulty.
- Record puzzle attempts and results.
- Track accuracy and performance by tactical theme.
- Adjust recommendations as the player improves.

### Example

If the historical analysis identifies missed knight forks as a recurring weakness:

1. Retrieve puzzles tagged with the relevant tactical theme.
2. Filter them by an appropriate difficulty.
3. Recommend a training session.
4. Record whether the player solved each puzzle.
5. Adjust future recommendations based on performance.

### Training Recommendations

The application should eventually provide:

- Daily training assignments.
- Personalized puzzle sessions.
- Weekly training priorities.
- Review exercises based on mistakes from previous games.
- Spaced repetition for previously missed tactical concepts.

### Acceptance Criteria

- The application can retrieve puzzles from the imported database.
- Puzzles are associated with relevant tactical categories.
- Puzzle attempts are recorded.
- Training recommendations reflect the player's historical weaknesses.

---

## 3.8 Progress Tracking

### Description

Provide a dashboard showing how the player's chess performance changes over time.

### Metrics

**Rating**
- Current Chess.com rating.
- Rating history.
- Rating progression toward 1500 Elo.

**Game Performance**
- Games played.
- Win/loss/draw distribution.
- Performance by color.
- Average evaluation loss.
- Blunders and mistakes per game.

**Chess Skills**
- Tactical accuracy.
- Fork recognition.
- Pin recognition.
- Hanging-piece frequency.
- Opponent-threat awareness.
- Endgame performance.
- Opening performance.

**Training**
- Puzzles attempted.
- Puzzle accuracy.
- Performance by theme.
- Training consistency.

### Acceptance Criteria

- The dashboard displays historical performance.
- The player can compare different time periods.
- Skill metrics can be tracked independently.
- The system can identify improving and declining areas.

---

# 4. User Experience and Main Screens

The initial application should contain five primary screens.

| Screen | Main functionality |
|---|---|
| Dashboard | Rating, performance, weaknesses, training priorities |
| Game History | Imported games and analysis status |
| Game Review | Interactive chessboard and engine analysis |
| AI Coach | Historical questions and coaching recommendations |
| Training | Personalized puzzles and training progress |

The interface should prioritize clarity and usability over visual complexity.

The player should be able to move naturally between a weakness, the historical game that demonstrates it, and a relevant training exercise.

---

# 5. Technical Architecture

## 5.1 Technology Stack

| Layer | Technology |
|---|---|
| Frontend | React + TypeScript |
| Chessboard | Chessground or another suitable interactive chessboard library |
| Chess utilities | chess.js |
| Backend | Java + Spring Boot |
| Database | PostgreSQL |
| Chess engine | Stockfish |
| AI | LLM API |
| Game source | Chess.com Published Data API |
| Puzzle source | Lichess Puzzle Database |

As built: Spring Boot 4.2 with Maven, Java 21, JdbcTemplate and Flyway; Vite, React 19 and TypeScript; react-chessboard (MIT) instead of Chessground (GPL).

## 5.2 Architecture

The application should initially use a modular monolithic architecture.

**Major backend modules:**

1. Game Import Service
2. PGN Processing Service
3. Chess Analysis Service
4. Mistake Classification Service
5. Player Intelligence Service
6. Puzzle Recommendation Service
7. AI Coaching Service
8. Progress Tracking Service

Stockfish should run as a separate process or worker communicating through the UCI protocol.

Analysis should run asynchronously.

PostgreSQL should serve as the persistent source of truth.

The AI coaching service should retrieve relevant historical records and provide grounded context to the LLM.

## 5.3 Initial Database Entities

| Entity | Purpose |
|---|---|
| users | Player information |
| games | Imported games |
| move_analyses | Position evaluations and engine recommendations |
| mistakes | Individual mistakes and supporting evidence |
| mistake_categories | Classification taxonomy |
| mistake_patterns | Recurring patterns across games |
| player_weaknesses | Current player profile |
| coach_insights | Historical coaching insights |
| puzzle_catalog | Imported Lichess puzzles |
| puzzle_attempts | Player puzzle performance |
| training_assignments | Recommended exercises |

The schema should support tracing every coaching recommendation back to actual game evidence.

---

# 6. Development Roadmap

Development should be incremental. The first objective is to ship a working game-analysis application before attempting advanced AI coaching.

## Phase 1: Game Import and Storage

**Deliverables**
- Spring Boot project.
- PostgreSQL integration.
- Chess.com username configuration.
- Game import functionality.
- PGN parsing.
- Game history screen.

**Completion criteria:** The application successfully imports and stores 20 games.

## Phase 2: Stockfish Integration

**Deliverables**
- Stockfish installation and UCI integration.
- Background analysis worker.
- Move evaluation.
- Best-move identification.
- Mistake classification based on evaluation loss.

**Completion criteria:** Imported games can be analyzed and their mistakes displayed.

## Phase 3: Game Review Interface

**Deliverables**
- Interactive chessboard.
- Move list.
- Evaluation bar.
- Mistake annotations.
- Engine recommendations.

**Completion criteria:** The player can replay a complete game and understand its major mistakes.

## Phase 4: Historical Weakness Tracking

**Deliverables**
- Mistake taxonomy.
- Historical aggregation.
- Recurring pattern detection.
- Weakness dashboard.
- Recent versus historical comparisons.

**Completion criteria:** The application can identify recurring mistakes across multiple games and link them to their original positions.

## Phase 5: AI Chess Coach

**Deliverables**
- LLM integration.
- Historical data retrieval.
- Evidence-based responses.
- Historical game references.
- Personalized recommendations.

**Completion criteria:** The coach can answer questions about the player's historical performance using actual stored game evidence.

## Phase 6: Personalized Training

**Deliverables**
- Lichess puzzle database integration.
- Puzzle search and filtering.
- Training assignments.
- Puzzle attempt tracking.
- Adaptive recommendations.

**Completion criteria:** The application can recommend relevant puzzles based on identified weaknesses and measure training performance.

## Phase 7: Progress and Refinement

**Deliverables**
- Rating dashboard.
- Skill progression.
- Weekly coaching reports.
- Training history.
- Improvement and regression detection.

**Completion criteria:** The application provides a useful longitudinal view of the player's chess development.

---

# 7. MVP Definition

The first release should be deliberately limited.

### MVP Features

1. Enter Chess.com username.
2. Import the latest 20 games.
3. Store games and PGNs in PostgreSQL.
4. Analyze games using Stockfish.
5. Identify inaccuracies, mistakes, and blunders.
6. Display an interactive chessboard.
7. Show engine evaluations and recommended moves.
8. Maintain a basic historical mistake summary.

### Explicitly Excluded From MVP

- Advanced AI coaching.
- Sophisticated cross-game pattern recognition.
- Automatic psychological or thought-process analysis.
- Adaptive training plans.
- Full Lichess puzzle integration.
- Multiple user accounts.
- Mobile applications.
- Real-time analysis during games.

These features should be introduced after the core game-analysis pipeline works reliably.

---

# 8. Non-Functional Requirements

## Performance
- Game import should not block normal application usage.
- Engine analysis should run asynchronously.
- Previously analyzed games should not need to be reanalyzed without a specific reason.
- Historical dashboard queries should remain responsive as the game database grows.

## Reliability
- Imported games must not be duplicated.
- Analysis jobs should be recoverable after failure.
- Historical records must persist across application restarts.
- Every coaching insight should be traceable to its evidence.

## Maintainability
- Keep chess analysis separate from AI coaching.
- Use modular backend services.
- Make engine depth configurable.
- Keep the LLM provider replaceable.
- Use versioned mistake classifications where appropriate.

## Accuracy and Trust
- Stockfish is the source of engine evaluations.
- The LLM must not invent chess positions, engine evaluations, or historical game examples.
- Uncertain classifications should be explicitly marked.
- Historical conclusions should use sufficient evidence.
- The system should distinguish correlation from causation.

---

# 9. Success Metrics

The primary product objective is to help the player progress from approximately 500 to 1500 Elo.

However, rating alone is not sufficient to measure the application's effectiveness.

### Product Metrics

- Percentage of imported games successfully analyzed.
- Percentage of significant mistakes with useful classifications.
- Accuracy of recurring weakness detection.
- Number of training recommendations completed.
- Puzzle accuracy by tactical category.
- Frequency of application usage.

### Chess Improvement Metrics

- Rating progression.
- Reduction in blunders per game.
- Reduction in recurring tactical mistakes.
- Improvement in puzzle accuracy.
- Improvement in average evaluation loss.
- Better performance in previously weak categories.

Rating progression should be measured over sufficient games and comparable time periods rather than relying on short-term fluctuations.

---

# 10. Risks and Limitations

| Risk | Mitigation |
|---|---|
| Stockfish identifies a bad move but not the underlying human reasoning | Combine engine analysis with tactical classification and player feedback |
| LLM produces inaccurate explanations | Ground answers in stored engine results and historical evidence |
| Mistake classifications are too simplistic | Start with a small taxonomy and expand as detection improves |
| Analysis consumes too many resources | Configure engine depth and prioritize important positions |
| Puzzle recommendations do not match actual weaknesses | Validate theme mapping and track training outcomes |
| Project scope becomes too large | Prioritize MVP and deliver in phases |
| Rating does not improve despite usage | Measure actual training behavior and refine recommendations |

---

# 11. Product Principles

The following principles should guide all development decisions:

1. **Improvement over information:** The objective is to make the player stronger, not simply show more chess statistics.
2. **Historical intelligence:** Every new game should contribute to the player's long-term profile.
3. **Evidence-based coaching:** Every major recommendation should be supported by actual game data.
4. **Targeted practice:** Training should address identified weaknesses rather than provide random exercises.
5. **Progressive complexity:** Start with basic tactical mistakes and introduce sophisticated chess concepts as the player improves.
6. **Persistent memory:** Player history must live independently of the LLM.
7. **Measurable improvement:** The application should track whether the player is actually improving.

---

# 12. Long-Term Product Vision

The long-term goal is to create a personal chess coach that understands the player's entire chess journey.

It should know:
- Which tactical patterns the player struggles with.
- Which weaknesses have improved.
- Which mistakes continue to recur.
- Which skills have recently deteriorated.
- What training is most valuable at the current rating.
- Which historical positions best demonstrate each weakness.

The application should evolve alongside the player.

At approximately 500 Elo, it may focus on hanging pieces and basic tactics.

At 1000 Elo, it may emphasize calculation, opponent threats, and tactical combinations.

At 1500 Elo, it may increasingly focus on positional understanding, planning, and endgame technique.

**The ultimate product promise: Every game teaches the application something about the player, and every training recommendation should help the player become better at chess.**

---

# 13. Future Features

Features to tackle as we go, after the MVP. Most need no paid service: they use Stockfish, the player's own imported games, or free Lichess data. Order is not fixed; Retry mistakes and Key moments build most directly on what already works.

| Feature | What it does | Built from | Status |
|---|---|---|---|
| Retry mistakes | Replay the position before each of the player's blunders and mistakes; the player tries to find the right move, checked against Stockfish | Stored analysis + Stockfish | Planned |
| Key moments | Jump straight to the turning points of a game (largest eval swings) | Stored evals | Planned |
| Puzzles by theme | Links to Lichess themed training (lichess.org/training/{theme}), ordered by the player's weaknesses: the game phase with the most blunders first, then a fixed beginner core (hanging piece, fork, mate in 1). No local puzzle database for now (see 3.7) | Lichess themed training (links) + Insights | Links built; local puzzle database not planned for now |
| Insights | Stats by opening, color, game phase (opening, middlegame, endgame) and time of day | Imported games + stored analysis | Planned |
| Opening explorer | What the player plays in each opening and how those games go, compared with common lines | Imported games + Lichess opening data | Planned |
| Endgame and drill practice | Play set positions (basic endgames, conversions) against Stockfish | Stockfish | Planned |
| Blunder explanations | Say why a blunder is a blunder (what it allows, what it misses) in plain words | Needs an LLM, or deterministic tactic detection first | Parked: no LLM budget yet |
| Coach explanations | The "why" behind good and best moves, and coaching answers (see 3.6) | Needs an LLM | Parked: no LLM budget yet |
| Brilliant moves | Detect and explain especially strong moves (for example a sound sacrifice) | Stockfish (MultiPV) + explanation | Parked with explanations |
