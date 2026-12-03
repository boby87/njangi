import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { ChatService, MessageGroupeItem } from './chat.service';

describe('ChatService', () => {
  let service: ChatService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ChatService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    sessionStorage.clear();
  });

  it('lists group messages and sends a new message via REST API', () => {
    let loaded: MessageGroupeItem[] = [];
    service.listerMessages('grp-42').subscribe((res) => {
      loaded = res;
    });

    const listReq = httpMock.expectOne(`${environment.apiUrl}/groupes/grp-42/chat/messages`);
    expect(listReq.request.method).toBe('GET');
    listReq.flush({ success: true, message: 'OK', data: [] });
    expect(loaded).toEqual([]);

    const sentList: MessageGroupeItem[] = [];
    service
      .envoyerMessage('grp-42', {
        contenu: 'Bonjour la tontine',
        auteurNom: 'Jean-Paul Mbarga',
        typeMessage: 'ANNONCE',
        epingle: true,
      })
      .subscribe((res) => {
        sentList.push(res);
      });

    const postReq = httpMock.expectOne(`${environment.apiUrl}/groupes/grp-42/chat/messages`);
    expect(postReq.request.method).toBe('POST');
    expect(postReq.request.body.typeMessage).toBe('ANNONCE');
    postReq.flush({
      success: true,
      message: 'Message publié',
      data: {
        id: 'm-1',
        groupeId: 'grp-42',
        auteurId: 'u-1',
        auteurNom: 'Jean-Paul Mbarga',
        auteurRole: 'PRESIDENT',
        typeMessage: 'ANNONCE',
        contenu: 'Bonjour la tontine',
        estEpingle: true,
        createdAt: '2026-12-03T12:00:00',
      },
    });

    expect(sentList[0]?.id).toBe('m-1');
    expect(sentList[0]?.estEpingle).toBe(true);
  });
});
