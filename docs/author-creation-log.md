# Author creation log

| Situation | What Catalog does |
| --- | --- |
| Name is blank or the birth date is in the future | Rejects the request before querying PostgreSQL. |
| No author matches the name | Creates an author with a generated ID. |
| Exactly one author has matching details and zero books | Reuses that author automatically. |
| Two or more authors qualify for reuse | Returns the eligible authors so the caller can choose by ID. |
| Same-name authors exist, but none qualify for reuse | Returns the same-name candidates. If the caller confirms a different person and no author qualifies after rechecking, it creates a new record. |
