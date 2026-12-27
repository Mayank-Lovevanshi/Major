import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import api from '../api';
import Pipeline from './Pipeline';

vi.mock('../api', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

const mockedApi = vi.mocked(api);

function renderPipeline() {
  return render(
    <MemoryRouter initialEntries={['/pipeline']}>
      <Routes>
        <Route path="/pipeline" element={<Pipeline />} />
        <Route path="/leads" element={<p>Leads refreshed</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

function submitPipeline() {
  const button = screen.getByRole('button', { name: /Run pipeline/ });
  fireEvent.submit(button.closest('form')!);
}

describe('Pipeline status polling', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.resetAllMocks();
    mockedApi.post.mockResolvedValue({ data: { runId: 12 } } as never);
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it.each(['COMPLETED', 'FAILED', 'PARTIALLY_COMPLETED', 'CANCELLED'])(
    'stops polling when the run reaches %s, even if RAG indexing is active',
    async (status) => {
      mockedApi.get.mockResolvedValue({
        data: {
          status,
          stage: status,
          discoveredCount: 1,
          processedCount: 1,
          errorMessage: null,
          metrics: { ragIndexingStatus: 'RUNNING' },
        },
      } as never);
      renderPipeline();

      await act(async () => {
        submitPipeline();
        submitPipeline();
        await Promise.resolve();
        await Promise.resolve();
      });
      expect(mockedApi.post).toHaveBeenCalledTimes(1);
      if (status === 'COMPLETED') expect(screen.getByText('Leads refreshed')).toBeTruthy();

      await act(async () => {
        await vi.advanceTimersByTimeAsync(5000);
      });
      expect(mockedApi.get).toHaveBeenCalledTimes(1);
    },
  );

  it('aborts the status request and clears its timer when leaving the page', async () => {
    mockedApi.get.mockResolvedValue({
      data: {
        status: 'RUNNING',
        stage: 'DISCOVERY',
        discoveredCount: 1,
        processedCount: 0,
        errorMessage: null,
        metrics: { ragIndexingStatus: 'PENDING' },
      },
    } as never);
    const page = renderPipeline();

    await act(async () => {
      submitPipeline();
      await Promise.resolve();
      await Promise.resolve();
    });
    const [, requestConfig] = mockedApi.get.mock.calls[0];

    page.unmount();
    expect(requestConfig?.signal?.aborted).toBe(true);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(5000);
    });
    expect(mockedApi.get).toHaveBeenCalledTimes(1);
  });
});
