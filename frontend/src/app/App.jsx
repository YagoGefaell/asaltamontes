import { AppRouter } from './router';
import PwaStatus from '../shared/components/PwaStatus';
import { PwaUpdateProvider } from '../features/pwa/PwaUpdateProvider';
import PushBridge from '../features/push/PushBridge';

function App() {
  return (
    <PwaUpdateProvider>
      <AppRouter />
      <PwaStatus />
      <PushBridge />
    </PwaUpdateProvider>
  );
}

export default App;

