export const isEmail = (value) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)

export function passwordRequirements(value) {
  return {
    length: value.length >= 8 && value.length <= 16,
    case: /[a-z]/.test(value) && /[A-Z]/.test(value),
    number: /[0-9]/.test(value),
    special: /[^A-Za-z0-9]/.test(value),
  }
}

export const isPasswordValid = (value) =>
  Object.values(passwordRequirements(value)).every(Boolean)

export const isNicknameValid = (value) =>
  /^[가-힣a-zA-Z]{2,10}$/.test(value)

export const isPhoneValid = (value) =>
  /^01[0-9]-?\d{3,4}-?\d{4}$/.test(value)

export const isBusinessNumberValid = (value) =>
  /^\d{3}-?\d{2}-?\d{5}$/.test(value)
