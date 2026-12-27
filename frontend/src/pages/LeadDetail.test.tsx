import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import api from '../api';
import LeadDetail from './LeadDetail';
import type { Lead } from './Leads';

vi.mock('../api', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}));

const mockedApi = vi.mocked(api);

const baseLead: Lead = {
  id: 42,
  companyName: 'Northstar Health',
  domain: 'northstar.example',
  industry: null,
  location: null,
  score: null,
  category: null,
  status: 'NEW',
  qualificationStatus: 'INSUFFICIENT_DATA',
  legacyScore: 85,
  legacyCategory: 'HOT',
  scoringModelVersion: 'evidence-v1',
  missingInformation: ['Describe the product or service being sold.'],
  scoringBreakdown: [],
  qualificationContext: null,
  lastQualifiedAt: null,
  qualificationFailureReason: null,
  sourceUrl: 'https://northstar.example',
};

function renderLead() {
  return render(
    <MemoryRouter initialEntries={['/leads/42']}>
      <Routes>
        <Route path="/leads/:id" element={<LeadDetail />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('LeadDetail qualification display', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  afterEach(() => cleanup());

  it('distinguishes insufficient research from a cold lead and labels the old score as legacy', async () => {
    mockedApi.get.mockResolvedValue({ data: baseLead } as never);
    renderLead();

    expect(await screen.findByText(/not a COLD classification/i)).toBeTruthy();
    expect(screen.getByText(/Legacy score: 85\/100 \(HOT\)/)).toBeTruthy();
    expect(screen.getAllByText('Unverified')).toHaveLength(2);
  });

  it('renders the dimension explanation, cited source, confidence, and last qualification time', async () => {
    const qualified: Lead = {
      ...baseLead,
      score: 82,
      category: 'HOT',
      qualificationStatus: 'QUALIFIED',
      legacyScore: null,
      legacyCategory: null,
      confidenceScore: 91,
      qualificationSummary: 'Evidence supports a strong potential fit.',
      scoringBreakdown: [{
        key: 'business_product_fit',
        points: 28,
        maximumPoints: 30,
        explanation: 'The company operates relevant patient analytics workflows.',
        evidence: [{
          quote: 'Northstar supports patient analytics workflows.',
          sourceUrl: 'https://northstar.example/about',
          sourceType: 'WEBSITE',
        }],
      }],
      lastQualifiedAt: '2026-12-27T00:00:00Z',
    };
    mockedApi.get.mockResolvedValue({ data: qualified } as never);
    renderLead();

    expect(await screen.findByText('Evidence supports a strong potential fit.')).toBeTruthy();
    expect(screen.getByText('The company operates relevant patient analytics workflows.')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'https://northstar.example/about' }).getAttribute('href'))
      .toBe('https://northstar.example/about');
    expect(screen.getByText('Confidence: 91%')).toBeTruthy();
    expect(screen.getByText(/Last qualified:/)).toBeTruthy();
  });

  it('submits the edited context when requalifying', async () => {
    const initial = {
      ...baseLead,
      qualificationContext: {
        productOrServiceDescription: 'Patient analytics platform',
        targetIndustries: ['Healthcare'],
        targetLocations: [],
        idealCompanySize: '',
        idealCustomerProfile: '',
        targetBusinessProblems: [],
        mandatoryCriteria: [],
        optionalCriteria: [],
      },
    };
    mockedApi.get.mockResolvedValue({ data: initial } as never);
    mockedApi.post.mockResolvedValue({ data: { ...initial, qualificationStatus: 'INSUFFICIENT_DATA' } } as never);
    renderLead();

    fireEvent.click(await screen.findByRole('button', { name: 'Requalify lead' }));

    await waitFor(() => expect(mockedApi.post).toHaveBeenCalledWith(
      '/leads/42/qualification',
      expect.objectContaining({ productOrServiceDescription: 'Patient analytics platform' }),
    ));
  });
});
