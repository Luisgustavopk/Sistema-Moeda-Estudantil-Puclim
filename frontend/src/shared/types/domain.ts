export type Role = 'ALUNO' | 'PROFESSOR' | 'EMPRESA'
export type PartnerKind = 'EMPRESA' | 'ENSINO' | 'BENEFICIARIA'
export type Category = 'Alimentação' | 'Material' | 'Eventos' | 'Descontos'

export interface Account {
  id: string
  role: Role
  name: string
  email: string
  login: string
  balance: number
  active: boolean
  cpf?: string
  rg?: string | null
  address?: string
  course?: string
  institutionId?: string
  department?: string
  cnpj?: string
  phone?: string
  description?: string
  partnerKind?: PartnerKind
  mustChangePassword?: boolean
}

export interface Institution {
  id: string
  name: string
}
export interface StudentSummary {
  id: string
  name: string
  course: string
  institution: string
}
export interface TeacherSummary {
  id: string
  name: string
  login: string
  department: string
  email: string
}
export interface StudentRegistration {
  name: string
  email: string
  login: string
  password: string
  cpf: string
  rg?: string | null
  address: string
  course: string
  institutionId: string
}
export interface PartnerRegistration {
  name: string
  email: string
  login: string
  password: string
  cnpj: string
  phone: string
  description: string
  partnerKind: PartnerKind
}
export interface ProfileUpdate {
  name: string
  email: string
  address?: string
  course?: string
  phone?: string
  description?: string
}
export type BenefitPolicyType =
  | 'CUSTO_FIXO'
  | 'DESCONTO_MOEDAS'
  | 'DESCONTO_PERCENTUAL'
  | 'BRINDE'
  | 'PROGRESSIVA'
  | 'MERITO'

export interface BenefitPolicyConfig {
  type: BenefitPolicyType
  discountCoins?: number
  minimumMerit?: number
  percentage?: number
  referencePrice?: number
  gift?: string
  tiers?: { minimumMerit: number; discountCoins: number }[]
}

export type AdditionalBenefitType = 'BRINDE' | 'DESCONTO_EXTRA' | 'CASHBACK'

export interface AdditionalBenefitConfig {
  key: string
  type: AdditionalBenefitType
  position: number
  discountCoins?: number | null
  gift?: string | null
  cashbackCoins?: number | null
}

export interface GrantedAdditionalBenefit {
  key: string
  type: AdditionalBenefitType
  position: number
  value: number
  description: string
}

export interface BenefitSnapshot {
  type: BenefitPolicyType
  version: number
  baseCost: number
  cost: number
  percentage?: number
  referencePrice?: number
  monetaryDiscount?: number
  gift?: string
  additionalBenefits?: GrantedAdditionalBenefit[]
}

export interface RedemptionPreview {
  balance: number
  eligible: boolean
  benefit: BenefitSnapshot
  validitySeconds?: number | null
}

export type RedemptionQuote = Pick<BenefitSnapshot, 'version' | 'cost'>

export interface Advantage {
  id: string
  companyId: string
  companyName: string
  name: string
  description: string
  photo: string
  category: Category
  cost: number
  active: boolean
  benefitPolicy?: BenefitPolicyConfig
  additionalBenefits?: AdditionalBenefitConfig[]
  validitySeconds?: number | null
}
export type AdvantageInput = Pick<
  Advantage,
  | 'name'
  | 'description'
  | 'photo'
  | 'category'
  | 'cost'
  | 'active'
  | 'benefitPolicy'
  | 'additionalBenefits'
  | 'validitySeconds'
>
export interface Transaction {
  id: string
  date: string
  kind:
    | 'COTA'
    | 'RECEBIMENTO'
    | 'ENVIO'
    | 'RESGATE'
    | 'ESTORNO_RESGATE'
    | 'MISSAO'
    | 'RESERVA'
    | 'LIBERACAO'
    | 'BONUS'
    | 'RECOMPENSA'
    | 'PREMIO'
    | 'DOACAO'
    | 'TRANSF_ENVIO'
    | 'TRANSF_ENTRADA'
  amount: number
  description: string
  counterpart?: string
  reason?: string
}
export interface Coupon {
  id: string
  advantageId: string
  code: string
  studentId: string
  studentName: string
  companyId: string
  companyName: string
  advantageName: string
  cost: number
  date: string
  status: 'VALIDO' | 'UTILIZADO' | 'DOADO' | 'CANCELADO' | 'EXPIRADO'
  usedAt?: string | null
  benefit?: BenefitSnapshot | null
  expiresAt?: string | null
  closedAt?: string | null
  lifecycleManaged?: boolean
}
export interface HistoryQuery {
  page?: number
  size?: number
  q?: string
}
export interface StatementQuery extends HistoryQuery {
  kind?: Transaction['kind'] | 'in' | 'out'
  from?: string
  to?: string
  zone?: string
}
export interface CouponQuery extends HistoryQuery {
  status?: Coupon['status']
}
export interface HistoryPage<T, S> {
  items: T[]
  page: number
  size: number
  total: number
  pages: number
  summary: S
}
export type StatementPage = HistoryPage<
  Transaction,
  {
    incoming: number
    outgoing: number
    recognizedStudents: number
  }
>
export type CouponPage = HistoryPage<
  Coupon,
  {
    available: number
    used: number
    donated: number
    canceled: number
    expired: number
  }
>
export interface ImportRow {
  line: number
  name: string
  cpf: string
  department: string
  email: string
  login: string
  error?: string
}
export interface ImportResult {
  created: number
  errors: { line: number; message: string }[]
  access: { name: string; login: string; temporaryPassword?: string }[]
}
export interface Notification {
  id: string
  subject: string
  body: string
  date: string
  recipient: string
  deliveryStatus?: 'PENDENTE' | 'ENVIADO'
  attempts?: number
}

export interface PuclimApi {
  session(): Promise<Account | null>
  login(login: string, password: string): Promise<Account>
  logout(): Promise<void>
  registerStudent(input: StudentRegistration): Promise<Account>
  registerPartner(input: PartnerRegistration): Promise<Account>
  institutions(): Promise<Institution[]>
  updateProfile(input: ProfileUpdate): Promise<Account>
  changePassword(currentPassword: string, password: string): Promise<Account>
  deleteAccount(): Promise<void>
  students(): Promise<StudentSummary[]>
  teachers(): Promise<TeacherSummary[]>
  importTeachers(rows: ImportRow[]): Promise<ImportResult>
  transactions(query?: StatementQuery): Promise<StatementPage>
  exportTransactions(query?: StatementQuery): Promise<Blob>
  transfer(
    studentId: string,
    amount: number,
    reason: string,
    requestKey?: string,
  ): Promise<Transaction>
  advantages(own?: boolean): Promise<Advantage[]>
  uploadPhoto(file: File): Promise<string>
  saveAdvantage(input: AdvantageInput, id?: string): Promise<Advantage>
  deleteAdvantage(id: string): Promise<void>
  redemptionPreview(id: string): Promise<RedemptionPreview>
  redeem(
    id: string,
    requestKey?: string,
    quote?: RedemptionQuote,
  ): Promise<Coupon>
  coupons(query?: CouponQuery): Promise<CouponPage>
  checkCoupon(code: string): Promise<Coupon>
  useCoupon(code: string): Promise<Coupon>
  cancelCoupon(code: string): Promise<Coupon>
  notifications(): Promise<Notification[]>
}
