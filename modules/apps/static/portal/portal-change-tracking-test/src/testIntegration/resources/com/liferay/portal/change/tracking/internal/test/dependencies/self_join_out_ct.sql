SELECT
 MainTable.mainTableId, MainTable.ctCollectionId
FROM
 MainTable
LEFT JOIN
 MainTable tempMainTable
ON
 MainTable.mainTableId < tempMainTable.mainTableId AND
 (
  tempMainTable.ctCollectionId IN (0, [$CT_COLLECTION_ID$]) AND
  NOT EXISTS (
   SELECT
    1
   FROM
    CTEntry
   WHERE
    CTEntry.ctCollectionId = [$CT_COLLECTION_ID$] AND
    CTEntry.modelClassNameId = [$MAIN_TABLE_CLASS_NAME_ID$] AND
    CTEntry.modelClassPK = tempMainTable.mainTableId AND
    tempMainTable.ctCollectionId = 0
  )
 )
WHERE
 tempMainTable.mainTableId IS NULL AND
 (
  MainTable.ctCollectionId IN (0, [$CT_COLLECTION_ID$]) AND
  NOT EXISTS (
   SELECT
    1
   FROM
    CTEntry
   WHERE
    CTEntry.ctCollectionId = [$CT_COLLECTION_ID$] AND
    CTEntry.modelClassNameId = [$MAIN_TABLE_CLASS_NAME_ID$] AND
    CTEntry.modelClassPK = MainTable.mainTableId AND
    MainTable.ctCollectionId = 0
  )
 )