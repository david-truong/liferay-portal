SELECT
 MainTable.mainTableId, MainTable.ctCollectionId
FROM
 MainTable
LEFT JOIN
 MainTable tempMainTable
ON
 MainTable.mainTableId < tempMainTable.mainTableId AND
 tempMainTable.ctCollectionId = 0
WHERE
 tempMainTable.mainTableId IS NULL AND
 MainTable.ctCollectionId = 0