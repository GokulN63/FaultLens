-- Read-only. Run separately in each selected database after both migrations.
SELECT DATABASE() AS selected_database, VERSION() AS mysql_version;
SHOW TABLES;
DESCRIBE incidents;
DESCRIBE incident_neighbors;
SHOW CREATE TABLE incidents;
SHOW CREATE TABLE incident_neighbors;
SHOW INDEX FROM incidents;
SHOW INDEX FROM incident_neighbors;

-- Expect 19 columns on incidents and 6 on incident_neighbors.
SELECT table_name, COUNT(*) AS column_count
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name IN ('incidents','incident_neighbors')
GROUP BY table_name ORDER BY table_name;

-- The migration adds no application data. Existing counts must be preserved.
SELECT (SELECT COUNT(*) FROM incidents) AS incident_count,
       (SELECT COUNT(*) FROM incident_neighbors) AS neighbor_count;

-- Expect zero rows. Also detects an incident for which no children were written.
SELECT i.id, COUNT(n.id) AS saved_neighbors
FROM incidents AS i LEFT JOIN incident_neighbors AS n ON n.incident_id = i.id
GROUP BY i.id
HAVING COUNT(n.id) <> 5 OR COUNT(DISTINCT n.neighbor_rank) <> 5
   OR COUNT(DISTINCT n.training_case_id) <> 5;

-- Expect zero rows. Compare stored summaries with the actual labels, including REVIEW ties.
WITH votes AS (
    SELECT incident_id, label, COUNT(*) AS vote_count
    FROM incident_neighbors GROUP BY incident_id, label
)
SELECT i.id, i.predicted_cause, i.top_votes, MAX(v.vote_count) AS observed_top
FROM incidents AS i JOIN votes AS v ON v.incident_id = i.id
GROUP BY i.id, i.predicted_cause, i.top_votes
HAVING MAX(v.vote_count) <> i.top_votes
   OR (i.predicted_cause = 'REVIEW' AND MAX(v.vote_count) >= 3)
   OR (i.predicted_cause <> 'REVIEW'
       AND MAX(CASE WHEN v.label = i.predicted_cause THEN v.vote_count ELSE 0 END) < 3);
