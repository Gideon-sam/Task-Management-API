pipeline {
    agent any

    stages {
        stage('Build and test') {
            steps {
                dir('task-management-api') {
                    script {
                        if (isUnix()) {
                            sh 'sh ./mvnw -B clean verify'
                        } else {
                            bat 'mvnw.cmd -B clean verify'
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            junit testResults: 'task-management-api/target/*-reports/TEST-*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'task-management-api/target/site/jacoco*/**,task-management-api/target/*.jar',
                             allowEmptyArchive: true
        }
    }
}
