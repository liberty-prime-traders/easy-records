# Product search

`ProductSearchService` is shared by the organization product search (`OrganizationProductSearchService`) and the
location product search (`LocationProductPagedSearch`). Each tier supplies its own query builder; the filters in
`common/filters` are shared.

## Client-side mode

When a catalog holds no more products than `esr.product-search.client-side-filter-threshold`, the search returns every
product with `requireClientSideFilter = true`, whatever the parameters, and the client filters them itself.

## Barcodes

`barcodeValues` lists barcodes to search by, like the sale reference numbers on sale search: blank and repeated entries
are dropped (`ProductSearchParameters.withSanitizedBarcodeValues`), at most 20 are accepted, and a product matches when it
owns any of them. The other filters still apply on top.

- Each tier's fetcher (`OrganizationProductFetcher`, `LocationProductDtoFetcher`) resolves the barcodes, through
  `ProductBarcodeDataFetcher.findOwnersOfSearchedBarcodes`, to the org product ids owning them now, and hands them to
  its query builder; `BarcodeOwnerFilterStrategy` then filters by those ids, on `id` for organization products and on
  `product_id` for location products. Barcodes live in the organization schema, so the location query never joins them.
  The fetcher's `buildSearchQuery` is also the service's query builder, so the formatted debug query filters the same
  way. A text-strategy retry resolves the barcodes again.
- Barcodes that no product owns, expired ones included, resolve to an empty set and match nothing; they never widen the
  search to every product.
- In client-side mode the client matches barcodes itself: the first barcode searched loads every barcode of the
  organization once (`GET /secured/product-barcodes/all`) into its barcode multimap, and a product matches when one of
  its active barcodes is searched. The list carries expired barcodes too, so each product's entry in the multimap is
  complete and the product form's barcode panel can reuse it.
