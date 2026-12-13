// The tests need an empty MySQL or PostgreSQL database. Give the Jenkins agent the
// TEST_DB_URL, TEST_DB_USERNAME and TEST_DB_PASSWORD environment variables for it.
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
