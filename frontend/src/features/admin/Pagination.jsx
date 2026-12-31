// 화면에 보일 페이지 번호(1부터). 처음·끝·현재 주변만 남기고 나머지는 null(…)
function pageNumbers(current, total) {
  const shown = [...new Set([1, current - 1, current, current + 1, total])]
    .filter((n) => n >= 1 && n <= total).sort((a, b) => a - b)
  return shown.flatMap((n, i) => (i > 0 && n - shown[i - 1] > 1 ? [null, n] : [n]))
}

const SIZES = [10, 20, 50]

// page 는 0부터. size 와 onSizeChange 를 주면 오른쪽에 표시 개수 선택이 붙는다
export default function Pagination({ page, totalPages, onChange, size, onSizeChange }) {
  return (
    <div className="report-pager">
      <nav className="report-pages" aria-label="페이지">
        <button type="button" aria-label="이전 페이지" disabled={page === 0} onClick={() => onChange(page - 1)}>‹</button>
        {pageNumbers(page + 1, totalPages).map((n, i) => (n === null
          ? <span key={`gap${i}`}>…</span>
          : (
            <button key={n} type="button" aria-current={n === page + 1 ? 'page' : undefined}
              onClick={() => onChange(n - 1)}>{n}</button>
          )))}
        <button type="button" aria-label="다음 페이지" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>›</button>
      </nav>
      {onSizeChange && (
        <label className="report-size">표시 개수:
          <select value={size} onChange={(e) => onSizeChange(Number(e.target.value))}>
            {SIZES.map((n) => <option key={n} value={n}>{n}개씩 보기</option>)}
          </select>
        </label>
      )}
    </div>
  )
}
