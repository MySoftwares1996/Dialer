import {AppRegistry} from 'react-native';
import App from './src/App';
import InCallRoot from './src/incall/InCall';

// Two roots, one per native activity: MainActivity -> "Dialer", InCallActivity -> "InCall".
AppRegistry.registerComponent('Dialer', () => App);
AppRegistry.registerComponent('InCall', () => InCallRoot);
