import { AppRouter } from './router';
import PwaStatus from '../shared/components/PwaStatus';
import { PwaUpdateProvider } from '../features/pwa/PwaUpdateProvider';
import RotateNotice from '../shared/components/RotateNotice';

function App() {
  return (
    <PwaUpdateProvider>
      <AppRouter />
      <PwaStatus />
      <RotateNotice />
    </PwaUpdateProvider>
  );
}

export default App;

