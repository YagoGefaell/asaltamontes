import { AppRouter } from './router';
import PwaStatus from '../shared/components/PwaStatus';
import { PwaUpdateProvider } from '../features/pwa/PwaUpdateProvider';

function App() {
  return (
    <PwaUpdateProvider>
      <AppRouter />
      <PwaStatus />
    </PwaUpdateProvider>
  );
}

export default App;

