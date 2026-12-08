import { TypeCotisation } from './cotisation.model';

export type ModePaiement = 'CASH' | 'ORANGE_MONEY' | 'MTN_MOMO' | 'CARTE_BANCAIRE' | 'CARTE';
export type StatutPaiement =
  | 'INITIE'
  | 'EN_ATTENTE_VALIDATION'
  | 'EN_COURS'
  | 'VALIDE'
  | 'REJETE'
  | 'ECHOUE'
  | 'ANNULE';

export interface Paiement {
  id: string;
  cotisationId?: string;
  groupeId: string;
  sessionId: string;
  membreId: string;
  membreNom: string;
  montantXaf: number;
  modePaiement: ModePaiement;
  typeCotisation: TypeCotisation;
  statut: StatutPaiement;
  cleIdempotence: string;
  referenceTransaction?: string;
  preuveUrl?: string; // Image du reçu signé obligatoire pour Cash
  commentaire?: string;
  valideParTresorierId?: string;
  datePaiement: string;
  dateValidation?: string;
}

export interface EnregistrerPaiementRequest {
  groupeId: string;
  sessionId: string;
  membreId: string;
  typeCotisation: TypeCotisation;
  montantXaf: number;
  modePaiement: ModePaiement;
  referenceTransaction?: string;
  preuveRecuBase64?: string; // Image base64 ou URL
  cleIdempotence: string;
  commentaire?: string;
}
