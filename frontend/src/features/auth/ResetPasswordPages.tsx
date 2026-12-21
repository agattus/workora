import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { apiFetch } from '../../lib/api'
import { AuthLayout } from './AuthLayout'

export function ResetRequestPage() {
  const form = useForm<{ email: string }>({
    resolver: zodResolver(z.object({ email: z.string().email() })),
    defaultValues: { email: '' },
  })
  const [message, setMessage] = useState<string | null>(null)
  const [devLink, setDevLink] = useState<string | null>(null)

  return (
    <AuthLayout title="Reset password" subtitle="We’ll create a reset link if the account exists.">
      <form
        className="space-y-4"
        onSubmit={form.handleSubmit(async (values) => {
          const result = await apiFetch<{ message: string; developmentLink: string | null }>('/auth/password-reset/request', {
            method: 'POST',
            body: JSON.stringify(values),
          })
          setMessage(result.message)
          setDevLink(result.developmentLink)
        })}
      >
        <div>
          <Label htmlFor="email">Email</Label>
          <Input id="email" type="email" {...form.register('email')} />
        </div>
        <Button type="submit" className="w-full">Send reset link</Button>
      </form>
      {message && <p className="mt-4 text-sm text-slate-600">{message}</p>}
      {devLink && (
        <p className="mt-2 break-all text-sm">
          Local development link: <Link className="text-brand-blue" to={new URL(devLink).pathname}>{devLink}</Link>
        </p>
      )}
      <p className="mt-4 text-sm"><Link className="text-brand-blue" to="/login">Back to sign in</Link></p>
    </AuthLayout>
  )
}

export function ResetConfirmPage() {
  const { token } = useParams()
  const navigate = useNavigate()
  const form = useForm<{ password: string }>({
    resolver: zodResolver(z.object({ password: z.string().min(10, 'Use at least 10 characters') })),
    defaultValues: { password: '' },
  })

  return (
    <AuthLayout title="Choose a new password" subtitle="This link can be used once.">
      <form
        className="space-y-4"
        onSubmit={form.handleSubmit(async (values) => {
          await apiFetch('/auth/password-reset/confirm', {
            method: 'POST',
            body: JSON.stringify({ token, password: values.password }),
          })
          navigate('/login')
        })}
      >
        <div>
          <Label htmlFor="password">New password</Label>
          <Input id="password" type="password" {...form.register('password')} />
        </div>
        {form.formState.errors.password && <p className="text-sm text-red-600">{form.formState.errors.password.message}</p>}
        <Button type="submit" className="w-full">Update password</Button>
      </form>
    </AuthLayout>
  )
}
