import { chooseOption } from './select-option'
import { expect, test, type Page } from '@playwright/test'

const suffix = Date.now().toString(36)
const password = 'Seguro@2026'
function documentNumber(base: string, cnpj = false) {
  let digits = base.split('').map(Number)
  for (let round = 0; round < 2; round++) {
    let sum = 0
    if (cnpj) {
      let weight = 2
      for (let index = digits.length - 1; index >= 0; index--) {
        sum += digits[index] * weight
        weight = weight === 9 ? 2 : weight + 1
      }
      digits.push(sum % 11 < 2 ? 0 : 11 - (sum % 11))
    } else {
      digits.forEach((digit, index) => {
        sum += digit * (digits.length + 1 - index)
      })
      digits.push((sum * 10) % 11 === 10 ? 0 : (sum * 10) % 11)
    }
  }
  return digits.join('')
}
const seed = String(Date.now()).slice(-9)
const cpf = documentNumber(seed)
const professorCpf = documentNumber(String(Number(seed) + 1).padStart(9, '0'))
const institutionCnpj = documentNumber(`${seed}001`, true)
const companyCnpj = documentNumber(`${seed}002`, true)
const login = async (page: Page, user: string, secret = password) => {
  await page.goto('/login')
  await page.getByLabel('Login ou e-mail').fill(user)
  await page.getByLabel('Senha', { exact: true }).fill(secret)
  await page.getByRole('button', { name: 'Entrar na minha conta' }).click()
  await expect(page).not.toHaveURL(/\/login$/)
}
const logout = async (page: Page) => {
  const menu = page.getByRole('button', { name: 'Abrir menu' })
  if (await menu.isVisible()) await menu.click()
  await page.getByRole('button', { name: 'Sair da conta' }).click()
  await expect(page).toHaveURL(/\/login$/)
}
async function registerPartner(
  page: Page,
  name: string,
  cnpj: string,
  kind: string,
) {
  await page.goto('/cadastro/empresa')
  await chooseOption(page.getByLabel('Tipo de organização'), kind)
  await page.getByLabel('Nome da organização').fill(`${name}${suffix}`)
  await page.getByLabel('CNPJ', { exact: true }).fill(cnpj)
  await page.getByLabel('Telefone com DDD').fill('31999999999')
  await page
    .getByLabel('E-mail de contato')
    .fill(`${name}${suffix}@example.test`)
  await page.getByLabel('Login', { exact: true }).fill(`${name}${suffix}`)
  await page.getByLabel('Senha', { exact: true }).fill(password)
  await page.getByLabel('Confirmar senha').fill(password)
  await page
    .getByRole('button', { name: 'Cadastrar minha organização' })
    .click()
  await expect(page).toHaveURL((url) => url.pathname === '/empresa')
}

test('US01–US20: cadastro, importação, transferência, catálogo, resgate e uso persistidos no backend real', async ({
  page,
}) => {
  await registerPartner(page, 'InstituicaoLive', institutionCnpj, 'ENSINO')
  await page.goto('/empresa/professores')
  await page.getByLabel('Arquivo CSV de professores').setInputFiles({
    name: 'professores.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from(
      `nome;cpf;departamento;email;login\nProfessor Live;${professorCpf};Engenharia;professor${suffix}@example.test;professor${suffix}\n`,
    ),
  })
  await expect(page.getByText('Pronto para importar')).toBeVisible()
  await page
    .getByRole('button', { name: 'Importar 1 professores válidos' })
    .click()
  const temporary = await page.locator('table code').innerText()
  await expect(page.getByText('1 professores importados.')).toBeVisible()
  await logout(page)

  await page.goto('/cadastro/aluno')
  await page.getByLabel('Nome completo').fill(`Aluno Live ${suffix}`)
  await page
    .getByLabel('E-mail', { exact: true })
    .fill(`aluno${suffix}@example.test`)
  await page.getByLabel('Login', { exact: true }).fill(`aluno${suffix}`)
  await page.getByLabel('CPF', { exact: true }).fill(cpf)
  await page.getByLabel('RG — opcional', { exact: true }).fill('MG123456')
  await page.getByLabel('Endereço completo').fill('Rua de Testes, 123')
  await chooseOption(page.getByLabel('Instituição de ensino'), {
    label: `InstituicaoLive${suffix}`,
  })
  await page.getByLabel('Curso', { exact: true }).fill('Engenharia de Software')
  await page.getByLabel('Senha', { exact: true }).fill(password)
  await page.getByLabel('Confirmar senha').fill(password)
  await page.getByRole('button', { name: 'Criar minha conta' }).click()
  await expect(page).toHaveURL((url) => url.pathname === '/aluno')
  await logout(page)

  await login(page, `professor${suffix}`, temporary)
  await expect(page).toHaveURL(/\/primeiro-acesso$/)
  await page.getByLabel('Senha temporária recebida').fill(temporary)
  await page.getByLabel('Nova senha', { exact: true }).fill(password)
  await page.getByLabel('Confirmar nova senha').fill(password)
  await page.getByRole('button', { name: 'Definir senha e continuar' }).click()
  await expect(page).toHaveURL(/\/professor$/)
  await page.goto('/professor/enviar')
  await page
    .getByRole('button', { name: new RegExp(`Aluno Live ${suffix}`) })
    .click()
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel('Quantidade de Pucoins').fill('150')
  await page
    .getByLabel('Por que este aluno merece o reconhecimento?')
    .fill('Excelente participação no laboratório.')
  await page.getByRole('button', { name: 'Revisar envio' }).click()
  await page.getByRole('button', { name: 'Confirmar envio' }).click()
  await expect(
    page.getByRole('heading', { name: 'Reconhecimento enviado!' }),
  ).toBeVisible()
  await page.goto('/professor/extrato')
  await expect(
    page.getByText('Excelente participação no laboratório.', { exact: false }),
  ).toBeVisible()
  await logout(page)

  await registerPartner(page, 'EmpresaLive', companyCnpj, 'EMPRESA')
  await page.goto('/empresa/vantagens/nova')
  await page.getByLabel('Nome da vantagem').fill(`Café Live ${suffix}`)
  await page
    .getByLabel('Descrição e instruções de uso')
    .fill('Apresente seu cupom para receber um café no balcão.')
  await page.getByLabel('Custo em Pucoins').fill('200')
  await page.getByLabel('Validade do cupom (dias)').fill('7')
  await chooseOption(page.getByLabel('Tipo de benefício'), 'DESCONTO_MOEDAS')
  await page.getByLabel('Desconto em Pucoins').fill('80')
  await page.locator('input[type=file]').setInputFiles({
    name: 'cafe.png',
    mimeType: 'image/png',
    buffer: Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGPg94kBAAElALjb7fUJAAAAAElFTkSuQmCC',
      'base64',
    ),
  })
  await page.getByRole('button', { name: 'Cadastrar vantagem' }).click()
  await expect(page).toHaveURL(/\/empresa\/vantagens$/)
  await logout(page)

  await login(page, `aluno${suffix}`)
  await expect(page).toHaveURL((url) => url.pathname === '/aluno')
  async function redeemOffer() {
    await page.goto('/aluno/catalogo')
    await page
      .locator('article')
      .filter({ hasText: `Café Live ${suffix}` })
      .getByRole('button')
      .click()
    await page.getByRole('button', { name: 'Quero resgatar' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByText('−120 Pucoins')).toBeVisible()
    await expect(
      dialog.getByText('Válido por 7 dias após o resgate.'),
    ).toBeVisible()
    await page.getByRole('button', { name: 'Confirmar resgate' }).click()
    await expect(
      dialog.getByRole('heading', { name: 'Sua conquista virou vantagem!' }),
    ).toBeVisible()
    const code = await dialog.locator('.coupon-code').innerText()
    await page.getByRole('link', { name: 'Ver meus cupons' }).click()
    return code
  }
  const canceledCode = await redeemOffer()
  const canceled = page.getByRole('article').filter({ hasText: canceledCode })
  await expect(canceled.getByText(/^Validade até /)).toBeVisible()
  const later = page
    .getByRole('region', { name: 'Nova personalização' })
    .getByRole('button', { name: 'Depois', exact: true })
  await expect
    .poll(() =>
      later.evaluateAll((buttons) => {
        const button = buttons[0] as HTMLButtonElement | undefined
        if (!button) return true
        if (!button.disabled) button.click()
        return false
      }),
    )
    .toBe(true)
  await page.setViewportSize({ width: 390, height: 844 })
  const darkMode = page.getByRole('button', { name: 'Ativar modo escuro' })
  if (await darkMode.isVisible()) await darkMode.click()
  await canceled
    .getByRole('button', { name: 'Cancelar resgate', exact: true })
    .click()
  const cancelDialog = page.getByRole('dialog', {
    name: 'Cancelar este resgate?',
  })
  await expect(cancelDialog).toContainText('120 Pucoins de volta no saldo')
  await page.setViewportSize({ width: 768, height: 900 })
  await expect(
    cancelDialog.getByRole('button', { name: 'Manter cupom' }),
  ).toBeVisible()
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true)
  await cancelDialog
    .getByRole('button', { name: 'Confirmar cancelamento' })
    .click()
  await expect(
    canceled.getByText('120 Pucoins devolvidos ao saldo.'),
  ).toBeVisible()
  await expect(
    canceled.getByRole('button', { name: 'Mostrar QR Code' }),
  ).toHaveCount(0)
  await page.setViewportSize({ width: 1440, height: 1000 })
  await page.getByRole('button', { name: 'Cancelados', exact: true }).click()
  await expect(canceled).toBeVisible()

  const code = await redeemOffer()
  await expect(page.getByText(code, { exact: true })).toBeVisible()
  await page.reload()
  await expect(page.getByText(code, { exact: true })).toBeVisible()
  await expect(
    page
      .getByRole('article')
      .filter({ hasText: code })
      .getByText('Desconto de 80 Pucoins.'),
  ).toBeVisible()
  await page.goto('/aluno/extrato')
  await expect(
    page.getByText('Excelente participação no laboratório.', { exact: false }),
  ).toBeVisible()
  await logout(page)

  await login(page, `EmpresaLive${suffix}`)
  await page.goto('/empresa/cupons')
  await page.getByLabel('Código do cupom').fill(code)
  await page.getByRole('button', { name: 'Conferir código' }).click()
  await page
    .getByRole('button', { name: 'Confirmar utilização', exact: true })
    .click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Confirmar utilização' })
    .click()
  await expect(page.getByText('Já utilizado', { exact: true })).toBeVisible()
  await logout(page)
  await login(page, `aluno${suffix}`)
  await page.goto('/aluno/cupons')
  await expect(page.getByText('Já utilizado', { exact: true })).toBeVisible()
  expect(
    await page.evaluate(() => localStorage.getItem('puclim.demo.v1')),
  ).toBeNull()
})

for (const width of [1440, 390]) {
  test(`cadastro individual de professores com validação, duplicidade e primeiro acesso (${width}px)`, async ({
    page,
  }, testInfo) => {
    test.setTimeout(90000)
    await page.setViewportSize({ width, height: 1000 })
    const unique = `${width}${suffix}`
    const firstCpf = documentNumber(String(Date.now() + width).slice(-9))
    const secondCpf = documentNumber(String(Date.now() + width + 1).slice(-9))
    await registerPartner(
      page,
      `InstituicaoIndividual${width}`,
      documentNumber(String(Date.now() + width).slice(-12), true),
      'ENSINO',
    )
    const institution = (await (
      await page.request.get('/api/auth/session')
    ).json()) as { id: string }
    await page.goto('/empresa/professores')
    await page
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    const dialog = page.getByRole('dialog')
    await dialog
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    await expect(dialog.getByText('Nome completo obrigatório.')).toBeVisible()
    await dialog
      .getByLabel('Nome completo')
      .fill(`Professor Individual ${unique}`)
    await dialog.getByLabel('CPF', { exact: true }).fill('11111111111')
    await dialog.getByLabel('Departamento', { exact: true }).fill('Computação')
    await dialog
      .getByLabel('E-mail', { exact: true })
      .fill(`individual${unique}@example.test`)
    await dialog
      .getByLabel('Login', { exact: true })
      .fill(`individual${unique}`)
    await dialog
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    await expect(dialog.getByText('CPF inválido.')).toBeVisible()
    await dialog.getByLabel('CPF', { exact: true }).fill(firstCpf)
    await dialog
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    await expect(
      dialog.getByRole('heading', {
        name: 'Professor cadastrado',
        exact: true,
      }),
    ).toBeVisible()
    const temporaryPassword = await dialog.locator('code').innerText()
    expect(temporaryPassword.length).toBeGreaterThanOrEqual(24)
    const team = page
      .locator('section')
      .filter({ has: page.getByRole('heading', { name: 'Equipe cadastrada' }) })
    await expect(
      team.getByText(`Professor Individual ${unique}`, { exact: true }),
    ).toBeVisible()
    await dialog
      .getByRole('button', { name: 'Cadastrar outro professor' })
      .click()
    await expect(dialog.getByLabel('Nome completo')).toHaveValue('')
    await dialog.getByLabel('Nome completo').fill(`Segundo Professor ${unique}`)
    await dialog.getByLabel('CPF', { exact: true }).fill(firstCpf)
    await dialog.getByLabel('Departamento', { exact: true }).fill('Engenharia')
    await dialog
      .getByLabel('E-mail', { exact: true })
      .fill(`segundo${unique}@example.test`)
    await dialog.getByLabel('Login', { exact: true }).fill(`segundo${unique}`)
    await dialog
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    await expect(dialog.getByRole('alert')).toContainText('já cadastrado')
    await expect(dialog.getByLabel('Nome completo')).toHaveValue(
      `Segundo Professor ${unique}`,
    )
    await expect(
      team.getByText(`Segundo Professor ${unique}`, { exact: true }),
    ).toHaveCount(0)
    await dialog.getByLabel('CPF', { exact: true }).fill(secondCpf)
    await dialog
      .getByRole('button', { name: 'Cadastrar professor', exact: true })
      .click()
    await expect(
      dialog.getByRole('heading', {
        name: 'Professor cadastrado',
        exact: true,
      }),
    ).toBeVisible()
    await dialog.getByRole('button', { name: 'Concluir', exact: true }).click()
    await expect(dialog).toHaveCount(0)
    await expect(
      team.getByText(`Segundo Professor ${unique}`, { exact: true }),
    ).toBeVisible()
    await expect(
      page.getByText(temporaryPassword, { exact: true }),
    ).toHaveCount(0)
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth,
      ),
    ).toBeTruthy()
    await page.screenshot({
      path: testInfo.outputPath(`individual-teachers-${width}.png`),
      fullPage: true,
    })
    await logout(page)
    await login(page, `individual${unique}`, temporaryPassword)
    await expect(page).toHaveURL(/\/primeiro-acesso$/)
    await page.getByLabel('Senha temporária recebida').fill(temporaryPassword)
    await page.getByLabel('Nova senha', { exact: true }).fill(password)
    await page.getByLabel('Confirmar nova senha').fill(password)
    await page
      .getByRole('button', { name: 'Definir senha e continuar' })
      .click()
    await expect(page).toHaveURL(/\/professor$/)
    const session = (await (
      await page.request.get('/api/auth/session')
    ).json()) as {
      institutionId: string
      balance: number
      mustChangePassword: boolean
    }
    expect(session.institutionId).toBe(institution.id)
    expect(session.balance).toBe(1000)
    expect(session.mustChangePassword).toBe(false)
  })
}
