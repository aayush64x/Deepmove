// Small building blocks shared by every page, so buttons, messages and empty pages look and behave the same.
import type { ButtonHTMLAttributes, ReactNode } from 'react'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'ghost'
  size?: 'normal' | 'small'
  // While true the button shows a spinner and cannot be clicked.
  busy?: boolean
}

export function Button({
  variant = 'secondary',
  size = 'normal',
  busy = false,
  className,
  disabled,
  children,
  ...rest
}: ButtonProps) {
  const classes = ['button', `button-${variant}`]
  if (size === 'small') classes.push('button-small')
  if (className) classes.push(className)
  return (
    <button type="button" className={classes.join(' ')} disabled={disabled || busy} aria-busy={busy} {...rest}>
      {busy && <Spinner />}
      {children}
    </button>
  )
}

export function Spinner() {
  return <span className="spinner" aria-hidden="true" />
}

// A full-width loading line for a page or a section that is still fetching.
export function Loading({ label }: { label: string }) {
  return (
    <p className="loading" role="status">
      <Spinner />
      {label}
    </p>
  )
}

// One line of feedback: what is happening, what worked, or what went wrong.
type Tone = 'info' | 'busy' | 'success' | 'error' | 'neutral'

export function Notice({ tone, children }: { tone: Tone; children: ReactNode }) {
  return (
    <p className={`notice notice-${tone}`} role={tone === 'error' ? 'alert' : 'status'}>
      {tone === 'busy' ? <Spinner /> : <span className="notice-dot" aria-hidden="true" />}
      <span>{children}</span>
    </p>
  )
}

// Shown in place of content that does not exist yet, with the one action that fixes it.
export function EmptyState({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty-state">
      <h2>{title}</h2>
      {children && <p>{children}</p>}
      {action && <div className="empty-state-action">{action}</div>}
    </div>
  )
}

export function PageHeader({
  title,
  subtitle,
  actions,
}: {
  title: ReactNode
  subtitle?: ReactNode
  actions?: ReactNode
}) {
  return (
    <div className="page-header">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="page-subtitle">{subtitle}</p>}
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </div>
  )
}

// A whole section that could not load: what failed, why, and optionally what to do.
export function ErrorBox({ title, message, children }: { title: string; message?: string; children?: ReactNode }) {
  return (
    <div className="error-box" role="alert">
      <p>
        <strong>{title}</strong>
      </p>
      {message && <p>{message}</p>}
      {children && <p>{children}</p>}
    </div>
  )
}
