import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import api from '../api';
import Monitoring from './Monitoring';

vi.mock('../api', () => ({
  default: { get: vi.fn() },
}));

const mockedApi = vi.mocked(api);
const run = {
  runId: 101,
  status: 'COMPLETED',
  stage: 'COMPLETED',
  discoveredCount: 10,
  processedCount: 10,
  successfulCount: 9,
  failedCount: 1,
  errorMessage: null,
  createdAt: '2026-12-27T09:30:01Z',
  metrics: {
    executionDurationMs: 65000,
    rejectedCount: 0,
    newCompanyCount: 7,
    reusedCompanyCount: 3,
    researchSuccessfulCount: 8,
    researchFailedCount: 1,
    researchDisallowedCount: 1,
    evidenceCollectedCount: 8,
    qualificationSuccessfulCount: 9,
    qualificationFailedCount: 1,
    qualificationSkippedCount: 0,
    qualificationInsufficientCount: 0,
    ragSuccessfulCount: 8,
    ragFailedCount: 1,
    ragSkippedCount: 0,
    ragQueuedCount: 0,
    ragRunningCount: 0,
    ragIndexingStatus: 'FAILED',
  },
};
const logs = [{
  id: 1,
  runId: 101,
  companyId: 22,
  stage: 'EXTRACTION',
  level: 'WARN' as const,
  message: 'Website extraction failed',
  durationMs: 840,
  createdAt: '2026-12-27T09:30:05Z',
}];
const ragJobs = [{
  jobId: 501,
  pipelineRunId: 101,
  companyId: 22,
  domain: 'northstar.example',
  status: 'FAILED',
  attempts: 3,
  lastError: 'Database constraint violation.',
  createdAt: '2026-12-27T09:30:05Z',
  updatedAt: '2026-12-27T09:30:12Z',
}];

describe('Pipeline monitoring', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mockedApi.get.mockImplementation((path) => Promise.resolve({
      data: path === '/pipeline/runs' ? [run] : path === '/pipeline/rag-indexing' ? ragJobs : logs,
    }) as never);
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it('shows run metrics and persistent execution logs', async () => {
    render(<MemoryRouter><Monitoring /></MemoryRouter>);

    expect(await screen.findByText('Website extraction failed')).toBeTruthy();
    expect(screen.getByText('Pipeline #101')).toBeTruthy();
    expect(screen.getByText('Successful')).toBeTruthy();
    expect(screen.getByText('Failed')).toBeTruthy();
    expect(screen.getByText('Company #22')).toBeTruthy();
    await waitFor(() => expect(mockedApi.get).toHaveBeenCalledWith(
      '/pipeline/runs/101/logs',
      expect.objectContaining({ params: { level: undefined, limit: 100 } }),
    ));
  });

  it('requests logs filtered by the selected level', async () => {
    render(<MemoryRouter><Monitoring /></MemoryRouter>);
    await screen.findByText('Website extraction failed');

    fireEvent.change(screen.getByRole('combobox', { name: 'Filter logs by level' }), {
      target: { value: 'ERROR' },
    });

    await waitFor(() => expect(mockedApi.get).toHaveBeenCalledWith(
      '/pipeline/runs/101/logs',
      expect.objectContaining({ params: { level: 'ERROR', limit: 100 } }),
    ));
  });

  it('shows asynchronous RAG indexing failures and their retry history', async () => {
    render(<MemoryRouter><Monitoring /></MemoryRouter>);

    expect(await screen.findByText('northstar.example')).toBeTruthy();
    expect(screen.getByText('Database constraint violation.')).toBeTruthy();
    expect(screen.getByText(/Attempt 3/)).toBeTruthy();
  });

  it('stops RAG status polling when indexing jobs finish', async () => {
    vi.useFakeTimers();
    let ragRequests = 0;
    mockedApi.get.mockImplementation((path) => Promise.resolve({
      data: path === '/pipeline/rag-indexing'
        ? [{
          ...ragJobs[0],
          status: ++ragRequests === 1 ? 'PENDING' : 'COMPLETED',
        }]
        : path === '/pipeline/runs' ? [run] : logs,
    }) as never);
    render(<MemoryRouter><Monitoring /></MemoryRouter>);

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000);
    });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(9000);
    });

    expect(ragRequests).toBe(2);
  });
});
