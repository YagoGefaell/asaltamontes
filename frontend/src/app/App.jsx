import { AppRouter } from './router';
import PwaStatus from '../shared/components/PwaStatus';
import { PwaUpdateProvider } from '../features/pwa/PwaUpdateProvider';
import PushBridge from '../features/push/PushBridge';
import InAppMessageBanner from '../features/messages/components/InAppMessageBanner';

function App() {
  return (
    <PwaUpdateProvider>
      <AppRouter />
      <PwaStatus />
      <PushBridge />
      <InAppMessageBanner />
    </PwaUpdateProvider>
  );
}

export default App;

