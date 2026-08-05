UPDATE applications
SET status = 'INTERVIEW'
WHERE status = 'INTERVIEWING';

UPDATE activities
SET description = REPLACE(description, 'INTERVIEWING', 'INTERVIEW')
WHERE description LIKE '%INTERVIEWING%';
