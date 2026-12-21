-- Allow Phase 2 manual coordinates without requiring a Phase 1 source document
ALTER TABLE extracted_coordinates
    ALTER COLUMN document_id DROP NOT NULL;
