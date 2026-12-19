(
 SELECT
  COUNT(*)
 FROM
  MainTable
 WHERE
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
)
UNION ALL
(
 SELECT
  COUNT(*)
 FROM
  ReferenceTable
 WHERE
  (
   ReferenceTable.ctCollectionId IN (0, [$CT_COLLECTION_ID$]) AND
   NOT EXISTS (
    SELECT
     1
    FROM
     CTEntry
    WHERE
     CTEntry.ctCollectionId = [$CT_COLLECTION_ID$] AND
     CTEntry.modelClassNameId = [$REFERENCE_TABLE_CLASS_NAME_ID$] AND
     CTEntry.modelClassPK = ReferenceTable.referenceTableId AND
     ReferenceTable.ctCollectionId = 0
   )
  )
)