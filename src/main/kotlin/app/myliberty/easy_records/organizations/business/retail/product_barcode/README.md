# Product barcode

Barcodes registered to organization products. Each row is one barcode value owned by one product, expired by setting `end_on`.

## Rules

- Values go through `StringUtils.normalize`, then must be digits only and 8, 12, 13 or 14 long. `BarcodeType` derives the type from the length: EAN-8, UPC-A, EAN-13, GTIN-14.
- The GS1 mod-10 check digit must be valid. It is the same algorithm for every GTIN length. `ProductBarcodeFormatRules` holds these format rules; `ProductBarcodeValidator` applies them and the checks that need the database.
- A product holds any number of barcodes, several of one type included: a product that groups brands (one "Lotion" for every lotion brand) carries each brand's UPC. Uniqueness is on the value alone, never on product and type.
- A value is owned by at most one product at a time. The service checks for an active owner before saving. A rejection carries a count headline as `message` and a `BarcodeConflict` per taken value in `body`, in the order the values were entered, each naming the owning product's id, name and reference. Attaching a value the product already owns succeeds and returns the existing barcode, with no new row. A partial unique index on `barcode_value WHERE end_on IS NULL` backs the check against concurrent registrations, and lets an expired value be registered again.
- Expiring is a soft delete. Expired rows stay for history: lookups and ownership checks ignore them, and the product's barcode list shows them with their `endOn`. Expiring an already expired barcode succeeds and returns it unchanged.
- A lookup rejects a malformed value with the same 400 as a registration. For a well-formed value it returns the type, the owning barcode and `owningProductId`, not the product. A value owned by a discontinued product is still reported as owned.
- Two values in one create that normalize to the same barcode are rejected as a duplicate entry.
- `OrganizationProductService.createProductWithBarcodes` registers the barcodes through `registerBarcodesOfNewProduct`, inside the product's transaction, so a rejected barcode rolls back the product. Validation reads every active owner, and every owning product, in one query each, and the barcodes are saved in one batch.
- Product reads for barcode responses go straight to the database through `OrganizationProductDataFetcher`. The product cache is used only when the product set is known to be small (under 1000 products).

## Endpoints

- `secured/products/with-barcodes` creates a product with its barcodes and requires `REGISTER_NEW_BARCODE`. An empty `barcodeValues` creates the product with none. The created barcodes come back on the product response's `persistedBarcodes`, each carrying `orgProductId` as the multimap key. The route takes `OrganizationProductWithBarcodesInsertDto`. The plain `secured/products` create takes `OrganizationProductInsertDto`, which has no `barcodeValues`, so the permission cannot be skipped by choosing the other route.
- `secured/product-barcodes/{orgProductId}` attaches one barcode to an existing product. Requires `REGISTER_NEW_BARCODE`.
- `secured/product-barcodes/{productBarcodeId}/expire` expires a barcode. Requires `EXPIRE_REGISTERED_BARCODE`.
- `secured/product-barcodes/lookup` and `secured/product-barcodes?orgProductId=` (every barcode of a product: active ones first, then expired ones, each oldest first) need no extra permission beyond the inventory module.

## Scope

Sale lines do not carry barcodes. Sale activity capture is not part of this package.
