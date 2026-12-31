// 변경 전/후 값 비교. 카페 이력은 { cafe, spaceInfo, images } 중첩 스냅샷이라 항목 단위로 펼친다.
const IGNORED = /(^|\.)(created_at|updated_at)$/
const isObject = (value) => value !== null && typeof value === 'object' && !Array.isArray(value)

export function flatten(value, prefix = '', out = {}) {
  if (isObject(value)) {
    Object.entries(value).forEach(([key, child]) => flatten(child, prefix ? `${prefix}.${key}` : key, out))
  } else if (prefix) {
    out[prefix] = value
  }
  return out
}

// 값이 달라진 항목(사유와 시각 컬럼 제외)
export function changes(before, after) {
  const a = flatten(before ?? {})
  const b = flatten(after ?? {})
  return [...new Set([...Object.keys(a), ...Object.keys(b)])]
    .filter((key) => key !== 'reason' && !IGNORED.test(key)
      && JSON.stringify(a[key] ?? null) !== JSON.stringify(b[key] ?? null))
    .map((key) => ({ key, before: a[key], after: b[key] }))
}
