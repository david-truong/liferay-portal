SELECT
 mainTable.mainTableId, mainTable.companyId, mainTable.groupId, mainTable.name, mainTable.ctCollectionId
FROM
 MainTable mainTable
WHERE
 mainTable.mainTableId IN (
  SELECT
   referenceTable.mainTableId
  FROM
   ReferenceTable referenceTable
  WHERE
   referenceTable.name = ? AND
   (
    referenceTable.ctCollectionId IN (0, [$CT_COLLECTION_ID$]) AND
    NOT EXISTS (
     SELECT
      1
     FROM
      CTEntry
     WHERE
      CTEntry.ctCollectionId = [$CT_COLLECTION_ID$] AND
      CTEntry.modelClassNameId = [$REFERENCE_TABLE_CLASS_NAME_ID$] AND
      CTEntry.modelClassPK = referenceTable.referenceTableId AND
      referenceTable.ctCollectionId = 0
    )
   )
 ) AND
 (
  mainTable.ctCollectionId IN (0, [$CT_COLLECTION_ID$]) AND
  NOT EXISTS (
   SELECT
    1
   FROM
    CTEntry
   WHERE
    CTEntry.ctCollectionId = [$CT_COLLECTION_ID$] AND
    CTEntry.modelClassNameId = [$MAIN_TABLE_CLASS_NAME_ID$] AND
    CTEntry.modelClassPK = mainTable.mainTableId AND
    mainTable.ctCollectionId = 0
  )
 )
ORDER BY
 mainTable.mainTableId ASC