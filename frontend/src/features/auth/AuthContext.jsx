import { useCallback, useMemo, useState } from 'react'
import { AuthContext } from './context'

const initialTerms = {
  age: false,
  service: false,
  privacy: false,
  location: false,
  marketing: false,
  notification: false,
  thirdParty: false,
  push: false,
  sms: false,
}

function getStoredSignup() {
  try {
    const stored = sessionStorage.getItem('beenteum-signup')
    return stored ? JSON.parse(stored) : {}
  } catch {
    return {}
  }
}

export function AuthProvider({ children }) {
  const stored = getStoredSignup()
  const [memberType, setMemberType] = useState(stored.memberType || 'user')
  const [terms, setTerms] = useState({ ...initialTerms, ...(stored.terms || {}) })
  const [signupResult, setSignupResult] = useState(stored.signupResult || null)

  const updateSignup = useCallback((nextMemberType, nextTerms) => {
    const next = {
      memberType: nextMemberType ?? memberType,
      terms: nextTerms ?? terms,
      signupResult,
    }
    if (nextMemberType !== undefined) setMemberType(nextMemberType)
    if (nextTerms !== undefined) setTerms(nextTerms)
    sessionStorage.setItem('beenteum-signup', JSON.stringify(next))
  }, [memberType, terms, signupResult])

  const setCompletedSignup = useCallback((result) => {
    setSignupResult(result)
    sessionStorage.setItem('beenteum-signup', JSON.stringify({
      memberType: result.memberType,
      terms,
      signupResult: result,
    }))
  }, [terms])

  const clearSignup = useCallback(() => {
    setMemberType('user')
    setTerms(initialTerms)
    setSignupResult(null)
    sessionStorage.removeItem('beenteum-signup')
  }, [])

  const value = useMemo(() => ({
    memberType,
    terms,
    signupResult,
    updateSignup,
    setCompletedSignup,
    clearSignup,
  }), [memberType, terms, signupResult, updateSignup, setCompletedSignup, clearSignup])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
