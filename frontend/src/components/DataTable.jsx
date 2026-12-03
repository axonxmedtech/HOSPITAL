import { useReactTable, getCoreRowModel, flexRender } from '@tanstack/react-table';
import React from 'react';
import useMediaQuery, { NARROW } from '../hooks/useMediaQuery';
import { SkeletonTable } from './Skeleton';

/** A column's header as plain text, for the phone card's labels. */
const headerText = (column) => {
  const h = column.columnDef.header;
  return typeof h === 'string' ? h : '';
};
/** Columns a phone card shows differently: no serial number or expand toggle; actions at the end. */
const SKIP_ON_CARD = /^(sno|s\.?no\.?|expand|select|#)$/i;

const DataTable = ({
  data,
  columns,
  pagination,
  loading,
  emptyState,
  expandedRowIds = [],
  renderExpandedRow = null,
  idAccessor = 'id',
}) => {
  const narrow = useMediaQuery(NARROW);
  const table = useReactTable({
    data,
    columns,
    getCoreRowModel: getCoreRowModel(),
    manualPagination: true, // We handle pagination via props (server-side)
  });

  if (loading) {
    return (
      <div className="animate-fade-in-up">
        <SkeletonTable rows={6} cols={columns.length || 5} />
      </div>
    );
  }

  if (!data.length && emptyState) {
    return emptyState;
  }

  // Page-number buttons are shown in fixed windows of 10 (1-10, 11-20, ...)
  // instead of one button per page — with many pages that grew unbounded and
  // broke the pagination bar's layout. The Previous/Next arrows still move
  // one page at a time, which naturally slides the visible window once the
  // page count crosses a window boundary.
  const PAGE_WINDOW_SIZE = 10;
  const pageCount = Math.max(0, Number.isFinite(pagination?.pageCount) ? pagination.pageCount : 1);
  const windowStart = pagination
    ? Math.floor(pagination.pageIndex / PAGE_WINDOW_SIZE) * PAGE_WINDOW_SIZE
    : 0;
  const windowEnd = Math.min(windowStart + PAGE_WINDOW_SIZE, pageCount);

  // Phone: one card per row, so nothing runs off the right edge of the screen.
  const cards = narrow && (
    <ul className="space-y-2">
      {table.getRowModel().rows.map((row) => {
        const cells = row
          .getVisibleCells()
          .filter(
            (c) =>
              !SKIP_ON_CARD.test(c.column.id) && !SKIP_ON_CARD.test(headerText(c.column).trim())
          );
        const actions = cells.filter((c) => c.column.id === 'actions');
        const fields = cells.filter((c) => c.column.id !== 'actions');
        const [first, ...rest] = fields;
        const rowId = row.original && row.original[idAccessor] ? row.original[idAccessor] : row.id;
        const isExpanded = Array.isArray(expandedRowIds) && expandedRowIds.includes(rowId);
        return (
          <li key={row.id} className="bg-white border border-neutral-200 rounded-xl p-3">
            {first && (
              <div className="font-semibold text-slate-900 text-sm">
                {flexRender(first.column.columnDef.cell, first.getContext())}
              </div>
            )}
            <dl className="mt-1 grid grid-cols-2 gap-x-3 gap-y-1 text-xs">
              {rest.map((c) => (
                <div key={c.id} className="min-w-0">
                  <dt className="text-slate-400 uppercase tracking-wide text-[10px]">
                    {headerText(c.column)}
                  </dt>
                  <dd className="text-slate-700 break-words">
                    {flexRender(c.column.columnDef.cell, c.getContext())}
                  </dd>
                </div>
              ))}
            </dl>
            {actions.length > 0 && (
              <div className="mt-2 flex justify-end">
                {actions.map((c) => (
                  <React.Fragment key={c.id}>
                    {flexRender(c.column.columnDef.cell, c.getContext())}
                  </React.Fragment>
                ))}
              </div>
            )}
            {isExpanded && renderExpandedRow && (
              <div className="mt-2">{renderExpandedRow(row)}</div>
            )}
          </li>
        );
      })}
    </ul>
  );

  // Only the table scrolls sideways (never the pagination under it), and the Actions column is
  // pinned to the right edge so its menu is reachable without scrolling (audit: doctor OPD list
  // and Super Admin hospitals had their first / last column cut off at 1440px).
  const isActions = (column) => /action/i.test(String(column.id || ''));
  return (
    <div>
      <div className="min-w-full align-middle">
        {cards || (
          <div className="overflow-x-auto border border-neutral-200 rounded-xl shadow-soft">
            <table className="min-w-full divide-y divide-neutral-200">
              <thead className="bg-neutral-50">
                {table.getHeaderGroups().map((headerGroup) => (
                  <tr key={headerGroup.id}>
                    {headerGroup.headers.map((header) => (
                      <th
                        key={header.id}
                        scope="col"
                        className={`px-4 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wider whitespace-nowrap ${isActions(header.column) ? 'sticky right-0 bg-neutral-50 text-right' : ''}`}
                      >
                        {header.isPlaceholder
                          ? null
                          : flexRender(header.column.columnDef.header, header.getContext())}
                      </th>
                    ))}
                  </tr>
                ))}
              </thead>
              <tbody className="bg-white divide-y divide-neutral-100">
                {table.getRowModel().rows.map((row) => {
                  const rowId =
                    row.original && row.original[idAccessor] ? row.original[idAccessor] : row.id;
                  const isExpanded =
                    Array.isArray(expandedRowIds) && expandedRowIds.includes(rowId);
                  return (
                    <React.Fragment key={row.id}>
                      <tr className="group hover:bg-neutral-50 transition-colors duration-200">
                        {row.getVisibleCells().map((cell) => (
                          <td
                            key={cell.id}
                            className={`px-4 py-3 whitespace-nowrap text-sm text-slate-700 ${isActions(cell.column) ? 'sticky right-0 bg-white group-hover:bg-neutral-50 text-right' : ''}`}
                          >
                            {flexRender(cell.column.columnDef.cell, cell.getContext())}
                          </td>
                        ))}
                      </tr>
                      {isExpanded && renderExpandedRow && (
                        <tr className="bg-neutral-50">
                          <td colSpan={row.getVisibleCells().length} className="px-4 py-3">
                            {renderExpandedRow(row)}
                          </td>
                        </tr>
                      )}
                    </React.Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination Controls */}
        {pagination && (
          <div className="bg-white px-6 py-3 mt-2 rounded-xl">
            {/* Mobile */}
            <div className="flex justify-between sm:hidden">
              <button
                type="button"
                onClick={() => pagination.onPageChange(pagination.pageIndex - 1)}
                disabled={pagination.pageIndex === 0}
                className="relative inline-flex items-center px-4 py-2 border border-neutral-300 text-sm font-medium rounded-xl text-slate-700 bg-white hover:bg-neutral-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
              >
                Previous
              </button>
              <button
                type="button"
                onClick={() => pagination.onPageChange(pagination.pageIndex + 1)}
                disabled={pagination.pageIndex >= pagination.pageCount - 1}
                className="ml-3 relative inline-flex items-center px-4 py-2 border border-neutral-300 text-sm font-medium rounded-xl text-slate-700 bg-white hover:bg-neutral-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
              >
                Next
              </button>
            </div>

            {/* Desktop — 3-column grid: left text | center nav | right spacer */}
            <div className="hidden sm:grid sm:grid-cols-3 sm:items-center">
              {/* Left — result count */}
              <p className="text-sm text-slate-500">
                Showing{' '}
                <span className="font-semibold text-slate-700">
                  {pagination.pageIndex * pagination.pageSize + 1}
                </span>{' '}
                –{' '}
                <span className="font-semibold text-slate-700">
                  {Math.min(
                    (pagination.pageIndex + 1) * pagination.pageSize,
                    pagination.totalItems
                  )}
                </span>{' '}
                of <span className="font-semibold text-slate-700">{pagination.totalItems}</span>{' '}
                results
              </p>

              {/* Center — page number buttons */}
              <div className="flex justify-center">
                <nav
                  className="relative z-0 inline-flex rounded-xl shadow-soft -space-x-px"
                  aria-label="Pagination"
                >
                  <button
                    type="button"
                    onClick={() => pagination.onPageChange(pagination.pageIndex - 1)}
                    disabled={pagination.pageIndex === 0}
                    className="relative inline-flex items-center px-2 py-2 rounded-l-xl border border-neutral-300 bg-white text-sm font-medium text-slate-500 hover:bg-neutral-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
                  >
                    <span className="sr-only">Previous</span>
                    <svg
                      className="h-5 w-5"
                      xmlns="http://www.w3.org/2000/svg"
                      viewBox="0 0 20 20"
                      fill="currentColor"
                      aria-hidden="true"
                    >
                      <path
                        fillRule="evenodd"
                        d="M12.707 5.293a1 1 0 010 1.414L9.414 10l3.293 3.293a1 1 0 01-1.414 1.414l-4-4a1 1 0 010-1.414l4-4a1 1 0 011.414 0z"
                        clipRule="evenodd"
                      />
                    </svg>
                  </button>
                  {[...Array(windowEnd - windowStart)].map((_, offset) => {
                    const i = windowStart + offset;
                    return (
                      <button
                        type="button"
                        key={i}
                        onClick={() => pagination.onPageChange(i)}
                        className={`relative inline-flex items-center px-4 py-2 border text-sm font-medium transition-colors ${
                          pagination.pageIndex === i
                            ? 'z-10 bg-primary-50 border-primary-500 text-primary-600'
                            : 'bg-white border-neutral-300 text-slate-500 hover:bg-neutral-50'
                        }`}
                      >
                        {i + 1}
                      </button>
                    );
                  })}
                  <button
                    type="button"
                    onClick={() => pagination.onPageChange(pagination.pageIndex + 1)}
                    disabled={pagination.pageIndex >= pagination.pageCount - 1}
                    className="relative inline-flex items-center px-2 py-2 rounded-r-xl border border-neutral-300 bg-white text-sm font-medium text-slate-500 hover:bg-neutral-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
                  >
                    <span className="sr-only">Next</span>
                    <svg
                      className="h-5 w-5"
                      xmlns="http://www.w3.org/2000/svg"
                      viewBox="0 0 20 20"
                      fill="currentColor"
                      aria-hidden="true"
                    >
                      <path
                        fillRule="evenodd"
                        d="M7.293 14.707a1 1 0 010-1.414L10.586 10 7.293 6.707a1 1 0 011.414-1.414l4 4a1 1 0 010 1.414l-4 4a1 1 0 01-1.414 0z"
                        clipRule="evenodd"
                      />
                    </svg>
                  </button>
                </nav>
              </div>

              {/* Right — spacer to balance the grid */}
              <div />
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export default DataTable;
