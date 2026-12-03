import type { ApiErrorPayload } from "./types";

export class ApiError extends Error {
  readonly status: number | null;
  readonly code: string | null;

  constructor(message: string, status: number | null, code: string | null = null) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }

  static async fromResponse(response: Response): Promise<ApiError> {
    const payload = (await response.json().catch(() => null)) as ApiErrorPayload | null;
    return new ApiError(
      payload?.message || `A API respondeu com o status ${response.status}.`,
      response.status,
      payload?.code ?? null,
    );
  }
}

/** Backend business-rule codes translated for people using the app. */
const CODE_MESSAGES: Record<string, string> = {
  SLOT_UNAVAILABLE: "Esse horário acabou de ser ocupado. Escolha outro horário.",
  OUTSIDE_BUSINESS_HOURS: "O horário escolhido está fora do funcionamento da barbearia.",
  BOOKING_LIMIT_REACHED: "Você já tem 3 agendamentos futuros nesta barbearia. Conclua ou cancele um antes de marcar outro.",
  TOO_FAR_AHEAD: "Os agendamentos podem ser feitos com até 60 dias de antecedência.",
  CANCELLATION_WINDOW_CLOSED: "O cancelamento online só é possível até 2 horas antes. Fale diretamente com a barbearia.",
  EMAIL_IN_USE: "Este e-mail já está cadastrado.",
  APPOINTMENTS_IN_PERIOD: "Há agendamentos ativos nesse período. Remarque ou cancele-os antes de bloquear.",
  BLOCK_OVERLAP: "Esse período se sobrepõe a um bloqueio que já existe.",
  INVALID_PERIOD: "Período inválido: o fim deve ser depois do início, no futuro e com no máximo 31 dias.",
  NO_BARBER_PROFILE: "Sua conta não está vinculada a um perfil de barbeiro.",
  APPOINTMENT_NOT_STARTED: "Só é possível iniciar ou concluir um atendimento a partir de 1 hora antes do horário marcado.",
  INVALID_STATUS_TRANSITION: "Essa mudança de status não é permitida para este agendamento.",
  APPOINTMENT_CLOSED: "Agendamentos concluídos ou cancelados não podem ser alterados.",
  SERVICE_INACTIVE: "O serviço selecionado está inativo.",
  BARBER_INACTIVE: "O profissional selecionado está inativo.",
  BARBER_ALREADY_LINKED: "Esse perfil de barbeiro já está vinculado a outra conta.",
  BARBER_REQUIRES_PROFILE: "Contas de barbeiro precisam estar vinculadas a um perfil.",
  CANNOT_CHANGE_OWNER: "A conta do proprietário não pode ser desativada.",
  ROLE_NOT_ALLOWED: "Não é possível criar outra conta de proprietário.",
  INVALID_BUSINESS_HOURS: "O horário de fechamento deve ser depois da abertura.",
  SESSION_REVOKED: "Sua sessão foi encerrada. Entre novamente.",
};

export function getFriendlyErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code && CODE_MESSAGES[error.code]) return CODE_MESSAGES[error.code];
    switch (error.status) {
      case 400:
        return "Confira os dados informados e tente novamente.";
      case 401:
        return "Você precisa entrar para continuar.";
      case 403:
        return "Você não tem permissão para fazer isso.";
      case 404:
        return "Não encontramos esse conteúdo.";
      case 409:
        return "Houve um conflito com o estado atual. Atualize a página e tente novamente.";
      case 422:
        return "Não foi possível concluir: a operação viola uma regra da barbearia.";
      default:
        return error.status && error.status >= 500
          ? "O servidor encontrou um erro. Tente novamente em instantes."
          : error.message;
    }
  }
  if (error instanceof Error && error.name === "AbortError") {
    return "A solicitação demorou mais que o esperado. Tente novamente.";
  }
  if (error instanceof TypeError) {
    return "Não foi possível conectar à API. Verifique se o backend está em execução e tente novamente.";
  }
  return "Ocorreu um erro inesperado. Tente novamente.";
}

export function isApiStatus(error: unknown, status: number): boolean {
  return error instanceof ApiError && error.status === status;
}
