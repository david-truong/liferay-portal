SELECT
 MainTable.mainTableId
FROM
 MainTable
LEFT JOIN
 ReferenceTable
ON
 ReferenceTable.mainTableId = MainTable.mainTableId AND
 ReferenceTable.ctCollectionId = 0
WHERE
 ReferenceTable.mainTableId IS NULL AND
 MainTable.ctCollectionId = 0
ORDER BY
 MainTable.mainTableId
ASC