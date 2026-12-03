import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ConfirmProvider, usePrompt } from './ConfirmContext';

function Asker({ onAnswer }) {
  const prompt = usePrompt();
  return (
    <button
      type="button"
      onClick={async () =>
        onAnswer(
          await prompt({
            title: 'New password',
            label: 'Password',
            type: 'password',
            confirmLabel: 'Save',
          })
        )
      }
    >
      Ask
    </button>
  );
}

describe('usePrompt (audit 2.8: no browser window.prompt)', () => {
  it('asks in the app dialog, masks a password and returns what was typed', async () => {
    let answer;
    render(
      <ConfirmProvider>
        <Asker onAnswer={(a) => (answer = a)} />
      </ConfirmProvider>
    );
    fireEvent.click(screen.getByRole('button', { name: 'Ask' }));
    const field = await screen.findByLabelText(/Password/);
    expect(field).toHaveAttribute('type', 'password');
    fireEvent.change(field, { target: { value: '  S3cret!pass ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(answer).toBe('S3cret!pass'));
  });

  it('resolves null when cancelled', async () => {
    let answer = 'unset';
    render(
      <ConfirmProvider>
        <Asker onAnswer={(a) => (answer = a)} />
      </ConfirmProvider>
    );
    fireEvent.click(screen.getByRole('button', { name: 'Ask' }));
    fireEvent.click(await screen.findByRole('button', { name: /Cancel/ }));
    await waitFor(() => expect(answer).toBeNull());
  });
});
