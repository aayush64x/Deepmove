package app.deepmove.analysis;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

// The analysis work queue, stored in `analysis_jobs` so it survives restarts.
//
// Job status:  queued -> running -> done
//                           \-> queued again (failed, attempts left) or failed (no attempts left)
//               queued or running -> cancelled (POST /api/analysis/cancel)
// The game's `analysis_status` follows along: queued, analyzing, analyzed, failed
// (and back to not_analyzed when its job is cancelled).
@Repository
public class AnalysisQueue {

    private static final Logger log = LoggerFactory.getLogger(AnalysisQueue.class);

    // A job is tried this many times before the game is marked failed.
    public static final int MAX_ATTEMPTS = 3;

    // Long engine errors are cut so a stack of messages cannot fill the table.
    private static final int MAX_ERROR_LENGTH = 1000;

    private final JdbcTemplate jdbcTemplate;

    public AnalysisQueue(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Adds a job for the game. Returns false (and changes nothing) when the game already has
    // a queued or running job: the partial unique index on analysis_jobs makes the insert a no-op.
    @Transactional
    public boolean enqueue(long gameId, long configId) {
        List<Long> insertedIds = jdbcTemplate.queryForList("""
                INSERT INTO analysis_jobs (game_id, config_id)
                VALUES (?, ?)
                ON CONFLICT (game_id) WHERE status IN ('queued', 'running') DO NOTHING
                RETURNING id
                """, Long.class, gameId, configId);
        if (insertedIds.isEmpty()) {
            return false;
        }
        jdbcTemplate.update("UPDATE games SET analysis_status = 'queued' WHERE id = ?", gameId);
        return true;
    }

    // Takes the oldest queued job and marks it running. Returns empty when nothing is queued.
    //
    // FOR UPDATE SKIP LOCKED: if another worker is claiming a job at the same moment, we skip
    // that row instead of waiting for it, so two workers never get the same job.
    // The job is switched to the config the worker will actually use (the engine settings may have
    // changed since it was queued).
    @Transactional
    public Optional<AnalysisJob> claimNext(long configId) {
        List<AnalysisJob> jobs = jdbcTemplate.query("""
                SELECT id, game_id, attempts FROM analysis_jobs
                WHERE status = 'queued'
                ORDER BY created_at, id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """,
                (resultSet, rowNumber) -> new AnalysisJob(
                        resultSet.getLong("id"),
                        resultSet.getLong("game_id"),
                        resultSet.getInt("attempts")));
        if (jobs.isEmpty()) {
            return Optional.empty();
        }
        AnalysisJob job = jobs.get(0);

        jdbcTemplate.update("""
                UPDATE analysis_jobs
                SET status = 'running', attempts = attempts + 1, locked_at = now(), config_id = ?
                WHERE id = ?
                """, configId, job.id());
        jdbcTemplate.update("UPDATE games SET analysis_status = 'analyzing' WHERE id = ?", job.gameId());
        return Optional.of(new AnalysisJob(job.id(), job.gameId(), job.attempts() + 1));
    }

    // The game's own status is set to 'analyzed' by the analyzer, together with the move labels.
    // A job cancelled meanwhile stays cancelled.
    public void markDone(AnalysisJob job) {
        jdbcTemplate.update("""
                UPDATE analysis_jobs SET status = 'done', finished_at = now(), last_error = NULL
                WHERE id = ? AND status = 'running'
                """, job.id());
    }

    // Puts the job back in the queue, or gives up after MAX_ATTEMPTS.
    // A job cancelled meanwhile stays cancelled: it is never queued again.
    @Transactional
    public void markFailed(AnalysisJob job, String error) {
        List<Long> stillRunning = jdbcTemplate.queryForList(
                "SELECT id FROM analysis_jobs WHERE id = ? AND status = 'running' FOR UPDATE",
                Long.class, job.id());
        if (stillRunning.isEmpty()) {
            return;
        }
        String shortError = error == null ? "unknown error" : error;
        if (shortError.length() > MAX_ERROR_LENGTH) {
            shortError = shortError.substring(0, MAX_ERROR_LENGTH);
        }

        if (job.attempts() >= MAX_ATTEMPTS) {
            jdbcTemplate.update("""
                    UPDATE analysis_jobs SET status = 'failed', last_error = ?, finished_at = now()
                    WHERE id = ?
                    """, shortError, job.id());
            jdbcTemplate.update("UPDATE games SET analysis_status = 'failed' WHERE id = ?", job.gameId());
            log.warn("Analysis of game {} failed {} times; giving up: {}", job.gameId(), job.attempts(), shortError);
        } else {
            jdbcTemplate.update("""
                    UPDATE analysis_jobs SET status = 'queued', last_error = ?, locked_at = NULL
                    WHERE id = ?
                    """, shortError, job.id());
            jdbcTemplate.update("UPDATE games SET analysis_status = 'queued' WHERE id = ?", job.gameId());
            log.warn("Analysis of game {} failed (attempt {}), will retry: {}", job.gameId(), job.attempts(), shortError);
        }
    }

    // Called once at startup. A job still 'running' then was cut off by a crash or a restart:
    // queue it again (positions already evaluated are kept, so it resumes), or fail it if it
    // has used all its attempts. Returns how many jobs were reset.
    @Transactional
    public int resetStaleJobs() {
        jdbcTemplate.update("""
                UPDATE games SET analysis_status = 'failed'
                WHERE id IN (SELECT game_id FROM analysis_jobs WHERE status = 'running' AND attempts >= ?)
                """, MAX_ATTEMPTS);
        jdbcTemplate.update("""
                UPDATE analysis_jobs
                SET status = 'failed', finished_at = now(), last_error = 'Interrupted by a restart'
                WHERE status = 'running' AND attempts >= ?
                """, MAX_ATTEMPTS);

        jdbcTemplate.update("""
                UPDATE games SET analysis_status = 'queued'
                WHERE id IN (SELECT game_id FROM analysis_jobs WHERE status = 'running')
                """);
        return jdbcTemplate.update("""
                UPDATE analysis_jobs SET status = 'queued', locked_at = NULL
                WHERE status = 'running'
                """);
    }

    // Cancels every queued and running job; their games go back to 'not_analyzed'.
    // Position evals already stored are kept, so a later analysis of the same game resumes.
    // Returns the cancelled jobs; the running ones still have to be stopped by the worker.
    @Transactional
    public List<CancelledJob> cancelAll() {
        List<CancelledJob> jobs = jdbcTemplate.query("""
                SELECT id, game_id, status FROM analysis_jobs
                WHERE status IN ('queued', 'running')
                FOR UPDATE
                """,
                (resultSet, rowNumber) -> new CancelledJob(
                        resultSet.getLong("id"),
                        resultSet.getLong("game_id"),
                        resultSet.getString("status").equals("running")));
        for (CancelledJob job : jobs) {
            jdbcTemplate.update(
                    "UPDATE analysis_jobs SET status = 'cancelled', finished_at = now() WHERE id = ?", job.id());
            jdbcTemplate.update("UPDATE games SET analysis_status = 'not_analyzed' WHERE id = ?", job.gameId());
        }
        return jobs;
    }

    public record CancelledJob(long id, long gameId, boolean wasRunning) {
    }

    public long countQueued() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM analysis_jobs WHERE status = 'queued'", Long.class);
        return count == null ? 0 : count;
    }
}
