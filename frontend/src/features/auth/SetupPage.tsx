import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useAuth } from '../../lib/auth'
import { AuthLayout } from './AuthLayout'

const schema = z.object({
  companyName: z.string().min(2, 'Company name is required'),
  ownerName: z.string().min(2, 'Your name is required'),
  email: z.string().email('Enter a valid email'),
  password: z.string().min(10, 'Use at least 10 characters'),
})

type FormValues = z.infer<typeof schema>

export function SetupPage() {
  const { bootstrap } = useAuth()
  const navigate = useNavigate()
  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { companyName: '', ownerName: '', email: '', password: '' },
  })

  return (
    <AuthLayout title="Create your company" subtitle="This local bootstrap is available only when no company exists yet.">
      <form
        className="space-y-4"
        onSubmit={form.handleSubmit(async (values) => {
          try {
            await bootstrap(values)
            navigate('/app/overview')
          } catch (error) {
            form.setError('root', { message: error instanceof Error ? error.message : 'Unable to create company' })
          }
        })}
      >
        <div>
          <Label htmlFor="companyName">Company name</Label>
          <Input id="companyName" {...form.register('companyName')} />
        </div>
        <div>
          <Label htmlFor="ownerName">Your name</Label>
          <Input id="ownerName" {...form.register('ownerName')} />
        </div>
        <div>
          <Label htmlFor="email">Work email</Label>
          <Input id="email" type="email" {...form.register('email')} />
        </div>
        <div>
          <Label htmlFor="password">Password</Label>
          <Input id="password" type="password" {...form.register('password')} />
        </div>
        {Object.values(form.formState.errors).map((error) =>
          error?.message ? <p key={error.message} className="text-sm text-red-600">{error.message}</p> : null,
        )}
        <Button type="submit" className="w-full" disabled={form.formState.isSubmitting}>Create company</Button>
      </form>
      <p className="mt-4 text-sm"><Link className="text-brand-blue" to="/login">Back to sign in</Link></p>
    </AuthLayout>
  )
}
