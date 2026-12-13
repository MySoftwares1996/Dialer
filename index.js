import 'react-native-gesture-handler';
import {AppRegistry, UIManager} from 'react-native';
import App from './src/App';
import {watchJsStalls} from './src/stallWatch';
import InCallRoot from './src/incall/InCall';

// Animated expand/collapse of list rows (LayoutAnimation) is opt-in on Android with the old architecture.
UIManager.setLayoutAnimationEnabledExperimental?.(true);

watchJsStalls();

// Two roots, one per native activity: MainActivity -> "Dialer", InCallActivity -> "InCall".
AppRegistry.registerComponent('Dialer', () => App);
AppRegistry.registerComponent('InCall', () => InCallRoot);
