-- REVIEW ONLY. NOT EXECUTED. Requires separate approval for DB writes.
-- SQL*Plus/SQLcl, dedicated session with AUTOCOMMIT OFF, no other pending work.
-- Fixed approval day: 2026-12-10, checked against Oracle TRUNC(SYSDATE).
-- No DDL, account changes, grant updates or automatic COMMIT.
SET AUTOCOMMIT OFF
SET SERVEROUTPUT ON
WHENEVER SQLERROR EXIT FAILURE ROLLBACK
DECLARE
  v_count PLS_INTEGER;
  v_id E3_DATASET.DATASET_ID%TYPE;
BEGIN
  IF TRUNC(SYSDATE) <> DATE '2026-12-10' THEN
    RAISE_APPLICATION_ERROR(-20001, 'Approval day changed: review dates before applying');
  END IF;
  -- Serialize this reviewed procedure on the existing dataset row.
  -- Other grant/hierarchy maintenance must not run concurrently.
  SELECT DATASET_ID INTO v_id FROM E3_DATASET
   WHERE DATASET_ID='SYN-full-009a46312bca' AND KIND='SYNTHETIC'
     AND START_ON<=DATE '2025-12-31' AND END_ON>=DATE '2026-01-01'
   FOR UPDATE NOWAIT;
  SELECT COUNT(*) INTO v_count FROM ACCOUNT
   WHERE ID=1 AND ROLE='DEVELOPER' AND ENABLED=1 AND REGISTRATION_PENDING=0;
  IF v_count<>1 THEN
    RAISE_APPLICATION_ERROR(-20002, 'Reviewed active DEVELOPER account unavailable');
  END IF;
  SELECT COUNT(*) INTO v_count FROM E3_ORG
   WHERE DATASET_ID='SYN-full-009a46312bca' AND ID='SALES_T1'
     AND NAME=UNISTR('\c601\c5c5 \ac00\c0c1 \d3001') AND KIND='TEAM'
     AND VALID_FROM<=DATE '2025-12-31'
     AND (VALID_TO IS NULL OR VALID_TO>=DATE '2026-01-01');
  IF v_count<>1 THEN
    RAISE_APPLICATION_ERROR(-20003, 'Reviewed leaf organization unavailable');
  END IF;
  SELECT COUNT(*) INTO v_count FROM E3_ORG_PARENT P
   WHERE P.DATASET_ID='SYN-full-009a46312bca' AND P.PARENT_ID='SALES_T1'
     AND P.VALID_FROM<DATE '2026-12-11'
     AND (P.VALID_TO IS NULL OR P.VALID_TO>DATE '2025-12-31')
     AND NOT EXISTS (SELECT 1 FROM E3_ORG_PARENT N
       WHERE N.DATASET_ID=P.DATASET_ID AND N.SUPERSEDES_ID=P.ID);
  IF v_count<>0 THEN
    RAISE_APPLICATION_ERROR(-20004, 'Descendants found: review automatic scope expansion');
  END IF;
  -- Never adopt an existing ID, even with identical contents.
  SELECT COUNT(*) INTO v_count FROM E3_ACCESS_GRANT
   WHERE DATASET_ID='SYN-full-009a46312bca'
     AND ID='I01P_A1_SALES_T1_HR_20261210';
  IF v_count<>0 THEN
    RAISE_APPLICATION_ERROR(-20005, 'Grant ID already exists: no duplicate or adoption');
  END IF;
  -- Preserve all existing grants; abort instead of altering/combining their scope.
  SELECT COUNT(*) INTO v_count FROM E3_ACCESS_GRANT
   WHERE DATASET_ID='SYN-full-009a46312bca'
     AND ACTOR_ACCOUNT_ID=1 AND CAPABILITY='HR_PROFILE_READ';
  IF v_count<>0 THEN
    RAISE_APPLICATION_ERROR(-20006, 'Existing HR grants found: preserve and review');
  END IF;
  INSERT INTO E3_ACCESS_GRANT
    (DATASET_ID,ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO)
  VALUES
    ('SYN-full-009a46312bca','I01P_A1_SALES_T1_HR_20261210',1,
     'HR_PROFILE_READ','ORG','SALES_T1',DATE '2025-12-31',DATE '2026-12-11');
  IF SQL%ROWCOUNT<>1 THEN
    RAISE_APPLICATION_ERROR(-20007, 'Unexpected inserted row count');
  END IF;
  SELECT COUNT(*) INTO v_count FROM E3_ACCESS_GRANT
   WHERE DATASET_ID='SYN-full-009a46312bca'
     AND ID='I01P_A1_SALES_T1_HR_20261210' AND ACTOR_ACCOUNT_ID=1
     AND CAPABILITY='HR_PROFILE_READ' AND SCOPE_KIND='ORG' AND ORG_ID='SALES_T1'
     AND VALID_FROM=DATE '2025-12-31' AND VALID_TO=DATE '2026-12-11';
  IF v_count<>1 THEN
    RAISE_APPLICATION_ERROR(-20008, 'Post-insert exact row verification failed');
  END IF;
  DBMS_OUTPUT.PUT_LINE('INSERTED=1; EXACT_MATCH=1; NOT COMMITTED');
EXCEPTION WHEN OTHERS THEN
  ROLLBACK;
  RAISE;
END;
/
-- STOP. Record the receipt and verify only this exact row in this session.
-- After separately approved review: COMMIT; otherwise ROLLBACK;
-- Do not disconnect with an unreviewed open transaction (clients may commit).
